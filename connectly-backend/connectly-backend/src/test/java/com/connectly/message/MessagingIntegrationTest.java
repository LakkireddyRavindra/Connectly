package com.connectly.message;

import com.connectly.block.service.BlockService;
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
        properties = "server.address=127.0.0.1")
class MessagingIntegrationTest {
    private final int port;
    private final JdbcClient db;
    private final JwtEncoder encoder;
    private final JsonMapper json;
    private final ConversationService conversations;
    private final MessageService messages;
    private final BlockService blocks;
    private final TransactionTemplate tx;
    private long a, b, outsider, chat;

    @Autowired
    MessagingIntegrationTest(@LocalServerPort int port, JdbcClient db, JwtEncoder encoder, JsonMapper json,
                             ConversationService conversations, MessageService messages, BlockService blocks,
                             TransactionTemplate tx) {
        this.port = port;
        this.db = db;
        this.encoder = encoder;
        this.json = json;
        this.conversations = conversations;
        this.messages = messages;
        this.blocks = blocks;
        this.tx = tx;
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
        chat = conversations.createDirect(a, b);
    }

    @AfterEach
    void cleanup() {
        db.sql("DELETE FROM conversations WHERE id=?").param(chat).update();
        db.sql("DELETE FROM users WHERE id IN (?,?,?)").params(a,b,outsider).update();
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
