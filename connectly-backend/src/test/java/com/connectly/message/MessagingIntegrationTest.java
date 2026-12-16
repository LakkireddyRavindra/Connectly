package com.connectly.message;

import com.connectly.block.service.BlockService;
import com.connectly.chatrequest.service.ChatRequestService;
import com.connectly.conversation.service.ConversationService;
import com.connectly.message.dto.ChatDtos.Send;
import com.connectly.message.service.MessageService;
import com.connectly.message.service.SendRateLimiter;
import java.net.URI;
import java.net.http.*;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.address=127.0.0.1", "connectly.chat.presence-grace=700ms"})
class MessagingIntegrationTest {
    private final int port;
    private final JdbcClient db;
    private final JwtEncoder encoder;
    private final JsonMapper json;
    private final ConversationService conversations;
    private final MessageService messages;
    private final BlockService blocks;
    private final TransactionTemplate tx;
    private final ChatRequestService requests;
    private long a, b, outsider, chat;

    @Autowired
    MessagingIntegrationTest(@LocalServerPort int port, JdbcClient db, JwtEncoder encoder, JsonMapper json,
                             ConversationService conversations, MessageService messages, BlockService blocks,
                             TransactionTemplate tx, ChatRequestService requests) {
        this.port = port;
        this.db = db;
        this.encoder = encoder;
        this.json = json;
        this.conversations = conversations;
        this.messages = messages;
        this.blocks = blocks;
        this.tx = tx;
        this.requests = requests;
    }

    private long user() {
        String name = "ws_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        return db.sql("""
                INSERT INTO users(username,email,password_hash,display_name)
                VALUES (?, ?, 'test-only', ?) RETURNING id
                """).params(name, name + "@example.test", name).query(Long.class).single();
    }

    @BeforeEach
    void setup() {
        a = user();
        b = user();
        outsider = user();
        requests.accept(b, requests.send(a,b).id());
        chat = conversations.list(a).getFirst().id();
    }

    @AfterEach
    void cleanup() {
        db.sql("DELETE FROM conversations WHERE id=?").param(chat).update();
        db.sql("DELETE FROM users WHERE id IN (?,?,?)").params(a,b,outsider).update();
    }

    private void listen(StompClient client, String queue) throws Exception {
        client.subscribe("/user/queue/" + queue);
        client.subscribe("/user/queue/errors");
        // A reply on this socket confirms both subscriptions were processed.
        client.send("delivered", "{\"messageId\":9223372036854775807}");
        client.payload("errors");
    }

    private String readThrough(long id) {
        return "{\"conversationId\":" + chat + ",\"upToMessageId\":" + id + "}";
    }

    private void receipt(StompClient client, long id, String status) throws Exception {
        var event = json.readTree(client.payload("receipts"));
        assertEquals(status, event.get("status").asString());
        assertEquals(id, event.get("messageId").asLong());
        assertEquals(chat, event.get("conversationId").asLong());
        assertEquals(b, event.get("userId").asLong());
    }

    @Test
    void deliveryAndCumulativeReadAreMonotonicAndOnlyCountIncomingMessages() throws Exception {
        long first = messages.send(a, new Send(chat, "one", "test")).id();
        long own = messages.send(b, new Send(chat, "own", "test")).id();
        long second = messages.send(a, new Send(chat, "two", "test")).id();
        long last = messages.send(a, new Send(chat, "three", "test")).id();
        db.sql("DELETE FROM message_receipts WHERE message_id=?").param(second).update();
        assertEquals(3, conversations.detail(chat,b).unreadCount());
        try (var sender = connect(a); var reader = connect(b)) {
            listen(sender, "receipts");
            String delivery = "{\"messageId\":" + first + "}";
            reader.send("delivered", delivery);
            receipt(sender, first, "DELIVERED");
            var deliveredAt = db.sql("SELECT delivered_at FROM message_receipts WHERE message_id=?")
                    .param(first).query(java.sql.Timestamp.class).single();
            assertEquals(3, conversations.detail(chat,b).unreadCount());
            reader.send("delivered", delivery);
            reader.send("read", readThrough(second));
            receipt(sender, second, "READ");
            assertEquals(1, conversations.detail(chat,b).unreadCount());
            assertEquals(1, conversations.list(a).getFirst().unreadCount());
            assertTrue(delivered(second));
            assertFalse(delivered(last));
            assertTrue(db.sql("""
                    SELECT user_id = ? AND delivered_at IS NULL AND read_at IS NULL
                    FROM message_receipts WHERE message_id = ?
                    """).params(a,own).query(Boolean.class).single());
            assertEquals(deliveredAt, db.sql("SELECT delivered_at FROM message_receipts WHERE message_id=?")
                    .param(first).query(java.sql.Timestamp.class).single());
            var readAt = db.sql("SELECT read_at FROM message_receipts WHERE message_id=?")
                    .param(second).query(java.sql.Timestamp.class).single();
            reader.send("read", readThrough(second));
            reader.send("read", readThrough(first));
            reader.send("delivered", delivery);
            reader.send("read", readThrough(last));
            receipt(sender, last, "READ");
            assertEquals(readAt, db.sql("SELECT read_at FROM message_receipts WHERE message_id=?")
                    .param(second).query(java.sql.Timestamp.class).single());
            assertEquals(0, conversations.list(b).getFirst().unreadCount());
        }
    }

    @Test
    void readRequiresMembershipAndAnAnchorInThisConversation() throws Exception {
        long id = messages.send(a, new Send(chat,"one","test")).id();
        long other = conversations.createDirect(a, outsider);
        try (var stranger = connect(outsider); var reader = connect(b)) {
            long foreign = messages.send(a, new Send(other,"two","test")).id();
            stranger.subscribe("/user/queue/errors");
            stranger.send("read", readThrough(id));
            assertEquals(404, json.readTree(stranger.payload("errors")).get("status").asInt());
            reader.subscribe("/user/queue/errors");
            reader.send("read", readThrough(foreign));
            assertEquals(404, json.readTree(reader.payload("errors")).get("status").asInt());
            assertEquals(1, conversations.detail(chat,b).unreadCount());
        } finally {
            db.sql("DELETE FROM conversations WHERE id=?").param(other).update();
        }
    }

    @Test
    void typingIsPrivateTransientAndBlockedInBothDirections() throws Exception {
        try (var sender = connect(a); var peer = connect(b); var stranger = connect(outsider)) {
            listen(peer, "typing");
            listen(stranger, "typing");
            sender.subscribe("/user/queue/errors");
            String start = "{\"conversationId\":" + chat + ",\"typing\":true}";
            sender.send("typing", start);
            var event = json.readTree(peer.payload("typing"));
            assertEquals(a, event.get("userId").asLong());
            assertTrue(event.get("typing").asBoolean());
            assertEquals(5000, event.get("expiresInMs").asInt());
            sender.send("typing", start.replace("true","false"));
            assertFalse(json.readTree(peer.payload("typing")).get("typing").asBoolean());
            stranger.send("typing", start);
            assertEquals(404, json.readTree(stranger.payload("errors")).get("status").asInt());
            blocks.block(a,b);
            sender.send("typing", start);
            assertEquals(403, json.readTree(sender.payload("errors")).get("status").asInt());
            peer.send("typing", start);
            assertEquals(403, json.readTree(peer.payload("errors")).get("status").asInt());
            peer.expectSilence();
            assertEquals(0, count());
            assertEquals(0, conversations.detail(chat,b).unreadCount());
        }
    }

    private void presence(StompClient observer, long user, boolean online) throws Exception {
        var event = json.readTree(observer.payload("presence"));
        assertEquals(user, event.get("userId").asLong());
        assertEquals(online, event.get("online").asBoolean());
    }

    @Test
    void presenceTracksTwoTabsAndCancelsOfflineDuringReconnect() throws Exception {
        try (var observer = connect(a); var stranger = connect(outsider)) {
            listen(observer, "presence");
            listen(stranger, "presence");
            try (var first = connect(b); var second = connect(b)) {
                presence(observer, b, true);
                second.subscribe("/user/queue/presence");
                presence(second, a, true);
                first.close();
                Thread.sleep(900);
                observer.expectSilence();
                stranger.expectSilence();
            }
            try (var reconnected = connect(b)) {
                Thread.sleep(900);
                observer.expectSilence();
            }
            presence(observer, b, false);
            stranger.expectSilence();
        }
    }

    @Test
    void presenceExcludesBlockedAndPendingRelationships() throws Exception {
        blocks.block(b,a);
        requests.send(outsider,b);
        try (var blocked = connect(a); var pending = connect(outsider)) {
            listen(blocked, "presence");
            listen(pending, "presence");
            try (var peer = connect(b)) {
                listen(peer, "presence");
                peer.expectSilence();
                blocked.expectSilence();
                pending.expectSilence();
            }
        }
    }

    private String token(long user, int seconds) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("connectly").subject(Long.toString(user))
                .issuedAt(now.minusSeconds(60)).expiresAt(now.plusSeconds(seconds)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private StompClient connect(long user) throws Exception {
        var client = new StompClient(port, token(user, 900));
        client.expect("CONNECTED");
        return client;
    }

    private String text(String id, String content) {
        return json.writeValueAsString(new Send(chat, id, content));
    }

    private int count() {
        return db.sql("SELECT count(*) FROM messages WHERE conversation_id=?")
                .param(chat).query(Integer.class).single();
    }

    @Test
    void untrustedOriginIsRejectedBeforeUpgrade() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var future = client.newWebSocketBuilder().header("Origin", "https://untrusted.invalid")
                    .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), new WebSocket.Listener() {});
            var failure = assertThrows(java.util.concurrent.CompletionException.class, future::join);
            var handshake = assertInstanceOf(WebSocketHandshakeException.class, failure.getCause());
            assertEquals(403, handshake.getResponse().statusCode());
        }
    }

    @Test
    void missingInvalidAndExpiredTokensRejected() throws Exception {
        for (String invalid : new String[]{null, "invalid", token(a, -1)}) {
            try (var client = new StompClient(port, invalid)) {
                client.expect("ERROR");
            }
        }
    }

    @Test
    void idleSubscriptionClosesAtTokenExpiry() throws Exception {
        try (var client = new StompClient(port, token(a, 3))) {
            client.expect("CONNECTED");
            client.subscribe("/user/queue/messages");
            client.expectExpiry();
        }
    }

    @Test
    void forbiddenSubscriptionsAndDirectBrokerSendsRejected() throws Exception {
        try (var client = connect(a)) {
            client.sendToBroker();
            client.expect("ERROR");
        }
        for (String destination : new String[]{"/topic/conversations/" + chat, "/topic/conversations/*",
                "/user/" + a + "/queue/messages", "/queue/messages", "/user/queue/**"}) {
            try (var client = connect(outsider)) {
                client.subscribe(destination);
                client.expect("ERROR");
            }
        }
    }

    @Test
    void noPushBeforeCommitOrAfterRollback() throws Exception {
        try (var sender = connect(a)) {
            sender.subscribe("/user/queue/acks");
            sender.subscribe("/topic/conversations/" + chat);
            tx.executeWithoutResult(status -> {
                messages.send(a, new Send(chat, "rollback", "test"));
                assertEquals(1, count());
                try {
                    sender.expectSilence();
                } catch (InterruptedException ex) {
                    throw new AssertionError(ex);
                }
                status.setRollbackOnly();
            });
            assertEquals(0, count());
            sender.expectSilence();
            messages.send(a, new Send(chat, "commit", "test"));
            assertEquals("SENT", json.readTree(sender.payload("acks")).get("status").asString());
        }
    }

    @Test
    void persistsThenPushesOnceAndOnlyRecipientCanAcknowledgeDelivery() throws Exception {
        try (var sender = connect(a); var receiver = connect(b)) {
            receiver.subscribe("/user/queue/messages");
            receiver.subscribe("/user/queue/errors");
            receiver.send("delivered", "{\"messageId\":1}");
            receiver.payload("errors");
            sender.subscribe("/user/queue/acks");
            sender.subscribe("/user/queue/errors");
            sender.send("send", text("retry", "first"));
            var received = json.readTree(receiver.payload("messages"));
            long id = received.get("id").asLong();
            assertEquals(1, count());
            var ack = json.readTree(sender.payload("acks"));
            assertEquals("SENT", ack.get("status").asString());
            assertEquals(id, ack.get("messageId").asLong());
            sender.send("send", text("retry", "different"));
            assertEquals(id, json.readTree(sender.payload("acks")).get("messageId").asLong());
            assertEquals(1, count());
            receiver.expectSilence();
            String delivery = "{\"messageId\":" + id + "}";
            sender.send("delivered", delivery);
            assertEquals(404, json.readTree(sender.payload("errors")).get("status").asInt());
            assertFalse(delivered(id));
            receiver.send("delivered", delivery);
            for (int n = 0; n < 100 && !delivered(id); n++) {
                Thread.sleep(30);
            }
            assertTrue(delivered(id));
        }
    }

    private boolean delivered(long id) {
        return db.sql("SELECT delivered_at IS NOT NULL FROM message_receipts WHERE message_id=? AND user_id=?")
                .params(id,b).query(Boolean.class).single();
    }

    private JsonNode resync(long user, String query, int expected) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + port + "/api/conversations/" + chat + "/messages?" + query);
        var request = HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + token(user,900)).build();
        try (var client = HttpClient.newHttpClient()) {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(expected, response.statusCode());
            return json.readTree(response.body());
        }
    }

    @Test
    void offlineRecipientResyncsInAscendingExclusivePages() throws Exception {
        try (var sender = connect(a)) {
            sender.subscribe("/user/queue/acks");
            sender.send("send", text("one", "first"));
            long first = json.readTree(sender.payload("acks")).get("messageId").asLong();
            sender.send("send", text("two", "second"));
            long second = json.readTree(sender.payload("acks")).get("messageId").asLong();
            var page = resync(b,"afterId=0&limit=1",200);
            assertTrue(page.get("hasNext").asBoolean());
            assertEquals(first, page.get("nextAfterId").asLong());
            var next = resync(b,"afterId=" + first,200);
            assertEquals(1, next.get("content").size());
            assertEquals(second, next.get("content").get(0).get("id").asLong());
            assertFalse(next.get("hasNext").asBoolean());
            resync(outsider,"afterId=0",404);
            resync(b,"beforeId=5&afterId=0",400);
        }
    }

    @Test
    void nonMemberBlockedAndInvalidSendsFailWithoutPersistence() throws Exception {
        try (var stranger = connect(outsider); var sender = connect(a)) {
            stranger.subscribe("/user/queue/errors");
            stranger.send("send", text("one", "test"));
            assertEquals(404, json.readTree(stranger.payload("errors")).get("status").asInt());
            sender.subscribe("/user/queue/errors");
            for (String invalid : new String[]{" ", "x".repeat(4001)}) {
                sender.send("send", text("invalid", invalid));
                assertEquals(400, json.readTree(sender.payload("errors")).get("status").asInt());
            }
            blocks.block(b,a);
            sender.send("send", text("blocked", "test"));
            assertEquals(403, json.readTree(sender.payload("errors")).get("status").asInt());
            assertEquals(0, count());
        }
    }

    @Test
    void rateLimitIsPerUser() {
        var limiter = new SendRateLimiter();
        for (int i = 0; i < 60; i++) {
            assertTrue(limiter.allow(a));
        }
        assertFalse(limiter.allow(a));
        assertTrue(limiter.allow(b));
    }
}
