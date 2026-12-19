package com.connectly.conversation;

import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.conversation.service.ConversationService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
@MockitoSpyBean(types = JdbcClient.class)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE, printOnlyOnFailure = false)
class ConversationIntegrationTest {
    private static final String ROOT = "/api/conversations";
    private final MockMvc mvc;
    private final JdbcClient db;
    private final JwtEncoder encoder;
    private final ConversationService conversations;
    private long alice;
    private long bob;
    private long outsider;
    private long chat;

    @Autowired
    ConversationIntegrationTest(MockMvc mvc, JdbcClient db, JwtEncoder encoder, ConversationService conversations) {
        this.mvc = mvc;
        this.db = db;
        this.encoder = encoder;
        this.conversations = conversations;
    }

    private long user() {
        String name = "conv_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        return db.sql("""
                INSERT INTO users(username,email,password_hash,display_name)
                VALUES (?, ?, 'test-only', ?) RETURNING id
                """).params(name, name + "@example.test", name).query(Long.class).single();
    }

    @BeforeEach
    void setup() {
        alice = user();
        bob = user();
        outsider = user();
        chat = conversations.createDirect(bob, alice);
    }

    private long message(long thread, long sender, String text) {
        return db.sql("""
                INSERT INTO messages(conversation_id,sender_id,client_message_id,message_type,content)
                VALUES (?, ?, ?, 'TEXT', ?) RETURNING id
                """).params(thread, sender, UUID.randomUUID().toString(), text).query(Long.class).single();
    }

    private ResultActions read(long caller, String suffix) throws Exception {
        return mvc.perform(get(ROOT + suffix).header("Authorization", bearer(caller)));
    }

    private String bearer(long caller) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("connectly").subject(Long.toString(caller))
                .issuedAt(now).expiresAt(now.plusSeconds(900)).build();
        var token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        return "Bearer " + token.getTokenValue();
    }

    private ResultActions rename(long caller, String name) throws Exception {
        return mvc.perform(put(ROOT + "/" + chat + "/nickname").header("Authorization", bearer(caller))
                .contentType("application/json").content("{\"nickname\":\"" + name + "\"}"));
    }

    @Test
    void nicknamesArePrivateAndCanBeReset() throws Exception {
        String original = conversations.detail(chat, alice).peer().displayName();
        rename(alice, "  College friend  ").andExpect(status().isOk())
                .andExpect(jsonPath("$.peer.nickname").value("College friend"));
        read(bob, "/" + chat).andExpect(jsonPath("$.peer.nickname").isEmpty());
        rename(bob, "Teammate").andExpect(status().isOk());
        read(alice, "").andExpect(jsonPath("$[0].peer.nickname").value("College friend"))
                .andExpect(jsonPath("$[0].peer.displayName").value(original));
        rename(alice, "").andExpect(status().isOk()).andExpect(jsonPath("$.peer.nickname").isEmpty());
        read(bob, "").andExpect(jsonPath("$[0].peer.nickname").value("Teammate"));
    }

    @Test
    void nicknameRejectsOutsidersAndLongNames() throws Exception {
        rename(outsider, "Unknown").andExpect(status().isNotFound());
        rename(alice, "a".repeat(51)).andExpect(status().isBadRequest());
    }

    @Test
    void eachSideSeesTheCorrectBlockDirection() throws Exception {
        db.sql("INSERT INTO user_blocks(blocker_id,blocked_id) VALUES (?,?)").params(alice,bob).update();
        read(alice, "/" + chat).andExpect(jsonPath("$.blockedByMe").value(true));
        read(bob, "").andExpect(jsonPath("$[0].blockedMe").value(true))
                .andExpect(jsonPath("$[0].blockedByMe").value(false));
    }

    @Test
    void personalAndGlobalActionsRespectSenderAndOriginalDeadline() throws Exception {
        long id = message(chat, alice, "First");
        String path = ROOT + "/" + chat + "/messages/" + id;
        var edit = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path)
                .contentType("application/json").content("{\"content\":\"Changed\"}");
        mvc.perform(edit.header("Authorization", bearer(alice))).andExpect(status().isOk());
        read(bob, "/" + chat + "/messages").andExpect(jsonPath("$.content[0].content").value("Changed"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(path + "?everyone=true")
                .header("Authorization", bearer(bob))).andExpect(status().isConflict());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(path + "?everyone=true")
                .header("Authorization", bearer(alice))).andExpect(status().isOk());
        read(bob, "/" + chat + "/messages").andExpect(jsonPath("$.content[0].deletedAt").isNotEmpty())
                .andExpect(jsonPath("$.content[0].content").isEmpty());
        long old = message(chat, alice, "Old");
        db.sql("UPDATE messages SET created_at = now() - interval '2 minutes' WHERE id=?").param(old).update();
        String prior = ROOT + "/" + chat + "/messages/" + old;
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(prior + "?everyone=true")
                .header("Authorization", bearer(alice))).andExpect(status().isConflict());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(prior)
                .header("Authorization", bearer(alice))).andExpect(status().isOk());
        read(alice, "/" + chat + "/messages").andExpect(jsonPath("$.content.length()").value(1));
        read(bob, "/" + chat + "/messages").andExpect(jsonPath("$.content.length()").value(2));
    }

    @Test
    void removePreservesHistoryDeleteClearsItAndOnlySendingRestoresTheList() throws Exception {
        message(chat, bob, "Private history");
        conversations.visibility(chat, alice, ConversationService.Visibility.HIDE);
        read(alice, "").andExpect(jsonPath("$").isEmpty());
        read(alice, "/connections").andExpect(jsonPath("$[0].peerId").value(bob));
        read(alice, "/" + chat + "/messages").andExpect(jsonPath("$.content.length()").value(1));
        read(alice, "").andExpect(jsonPath("$").isEmpty());
        message(chat, alice, "Back");
        read(alice, "").andExpect(jsonPath("$[0].id").value(chat));
        conversations.visibility(chat, alice, ConversationService.Visibility.DELETE);
        read(alice, "").andExpect(jsonPath("$").isEmpty());
        read(alice, "/" + chat + "/messages").andExpect(jsonPath("$.content").isEmpty());
        read(bob, "/" + chat + "/messages").andExpect(jsonPath("$.content.length()").value(2));
        message(chat, bob, "New");
        read(alice, "").andExpect(jsonPath("$[0].unreadCount").value(1));
        read(alice, "/" + chat + "/messages").andExpect(jsonPath("$.content.length()").value(1));
        conversations.visibility(chat, alice, ConversationService.Visibility.CLEAR);
        read(alice, "").andExpect(jsonPath("$[0].lastMessage").isEmpty());
    }

    @Autowired
    private com.connectly.message.service.ExpiredMessages cleanup;

    @Test
    void expiryIsProspectiveAndHiddenBeforeCleanup() throws Exception {
        message(chat, alice, "Permanent");
        conversations.disappearing(chat, bob, true);
        long limited = message(chat, alice, "Temporary");
        read(alice, "/" + chat).andExpect(jsonPath("$.disappearingSeconds").value(86400));
        conversations.disappearing(chat, alice, false);
        message(chat, bob, "Also permanent");
        assertEquals(1, db.sql("""
                SELECT count(*) FROM messages WHERE conversation_id = ?
                AND expires_at = created_at + interval '24 hours'
                """).param(chat).query(Integer.class).single());
        db.sql("UPDATE messages SET expires_at = now() - interval '1 second' WHERE id=?").param(limited).update();
        read(bob, "/" + chat + "/messages").andExpect(jsonPath("$.content.length()").value(2));
        cleanup.clean();
        assertTrue(db.sql("SELECT content IS NULL FROM messages WHERE id=?").param(limited).query(Boolean.class).single());
        assertThrows(ResourceNotFoundException.class, () -> conversations.disappearing(chat, outsider, true));
    }

    @Test
    void outsidersAndMissingConversationsHaveIdenticalErrors() throws Exception {
        mvc.perform(get(ROOT)).andExpect(status().isUnauthorized());
        assertThrows(ResourceNotFoundException.class, () -> conversations.assertMember(chat, outsider));
        conversations.assertMember(chat, alice);
        conversations.assertMember(chat, bob);
        for (String suffix : new String[]{"", "/messages"}) {
            for (long id : new long[]{chat, Long.MAX_VALUE}) {
                read(outsider, "/" + id + suffix).andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.message").value("Resource not found."));
            }
        }
        read(outsider, "").andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void emptyConversationShowsOnlyTheOtherPublicProfile() throws Exception {
        read(alice, "/" + chat).andExpect(status().isOk()).andExpect(jsonPath("$.peer.id").value(bob))
                .andExpect(jsonPath("$.peer.email").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.peer.passwordHash").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.lastMessage").isEmpty())
                .andExpect(jsonPath("$.unreadCount").value(0));
        read(bob, "/" + chat).andExpect(jsonPath("$.peer.id").value(alice));
        read(bob, "/" + chat + "/messages").andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void summaryCountsOnlyIncomingMessagesWithoutCallerReadReceipt() throws Exception {
        long seen = message(chat, bob, "read");
        long delivered = message(chat, bob, "delivered");
        message(chat, bob, "no receipt");
        long latest = message(chat, alice, "x".repeat(140));
        db.sql("""
                INSERT INTO message_receipts(message_id, user_id, delivered_at, read_at)
                VALUES (?, ?, now(), now()), (?, ?, now(), NULL), (?, ?, now(), now())
                """).params(seen, alice, delivered, alice, delivered, bob).update();
        read(alice, "").andExpect(status().isOk()).andExpect(jsonPath("$[0].unreadCount").value(2))
                .andExpect(jsonPath("$[0].lastMessage.id").value(latest))
                .andExpect(jsonPath("$[0].lastMessage.preview").value("x".repeat(120)));
        read(bob, "/" + chat).andExpect(jsonPath("$.unreadCount").value(1));
        read(alice, "/" + chat + "/messages").andExpect(jsonPath("$.content[0].content").value("x".repeat(140)));
        read(alice, "/" + chat).andExpect(jsonPath("$.unreadCount").value(2));
    }

    @Test
    void cursorIsExclusiveNewestFirstAndStableAcrossNewInserts() throws Exception {
        long oldest = message(chat, alice, "one");
        long other = conversations.createDirect(alice, outsider);
        message(other, outsider, "separate");
        long middle = message(chat, bob, "two");
        long newest = message(chat, alice, "three");
        String history = "/" + chat + "/messages?limit=2";
        read(alice, history).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(newest))
                .andExpect(jsonPath("$.content[1].id").value(middle))
                .andExpect(jsonPath("$.nextBeforeId").value(middle))
                .andExpect(jsonPath("$.hasNext").value(true));
        message(chat, bob, "new arrival");
        read(alice, history + "&beforeId=" + middle).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(oldest))
                .andExpect(jsonPath("$.nextBeforeId").isEmpty())
                .andExpect(jsonPath("$.hasNext").value(false));
        read(alice, history + "&beforeId=" + oldest).andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void cursorBounds() throws Exception {
        for (String query : new String[]{"limit=0", "limit=101", "beforeId=-1"}) {
            read(alice, "/" + chat + "/messages?" + query).andExpect(status().isBadRequest());
        }
    }

    @Test
    void listUsesOneJdbcQueryForOneOrManyConversations() throws Exception {
        clearInvocations(db);
        read(alice, "").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        verify(db, times(1)).sql(anyString());

        for (int i = 0; i < 10; i++) {
            long peer = user();
            message(conversations.createDirect(alice, peer), peer, "test");
        }
        message(conversations.createDirect(bob, outsider), outsider, "private");
        clearInvocations(db);
        read(alice, "").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(11));
        verify(db, times(1)).sql(anyString());
    }
}
