package com.connectly.chatrequest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "connectly.chat.rejection-cooldown=1d")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE, printOnlyOnFailure = false)
class ChatRequestIntegrationTest {
    private static final String ROOT = "/api/chat-requests";
    private final MockMvc mvc;
    private final JdbcClient db;
    private final JwtEncoder encoder;
    private final JsonMapper json;
    private long a;
    private long b;
    private long c;

    @Autowired
    ChatRequestIntegrationTest(MockMvc mvc, JdbcClient db, JwtEncoder encoder, JsonMapper json) {
        this.mvc = mvc;
        this.db = db;
        this.encoder = encoder;
        this.json = json;
    }

    private long user() {
        String name = "req_" + UUID.randomUUID().toString().replace("-", "").substring(0, 22);
        return db.sql("""
                INSERT INTO users(username,email,password_hash,display_name)
                VALUES (?, ?, 'test-only', ?) RETURNING id
                """).params(name, name + "@example.test", name).query(Long.class).single();
    }

    @BeforeEach
    void setup() {
        a = user();
        b = user();
        c = user();
    }

    @AfterEach
    void cleanup() {
        db.sql("DELETE FROM conversations WHERE user_low_id IN (?,?,?) AND user_high_id IN (?,?,?)")
                .params(a,b,c,a,b,c).update();
        db.sql("DELETE FROM users WHERE id IN (?,?,?)").params(a,b,c).update();
    }

    private ResultActions as(long user, MockHttpServletRequestBuilder request) throws Exception {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("connectly").subject(Long.toString(user))
                .issuedAt(now).expiresAt(now.plusSeconds(900)).build();
        var jwt = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        return mvc.perform(request.header("Authorization", "Bearer " + jwt.getTokenValue()));
    }

    private ResultActions send(long sender, long receiver) throws Exception {
        return as(sender, post(ROOT).contentType("application/json")
                .content("{\"receiverId\":" + receiver + "}"));
    }

    private long pending(long sender, long receiver) throws Exception {
        var result = send(sender, receiver).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    private ResultActions act(long caller, long id, String action) throws Exception {
        return as(caller, post(ROOT + "/" + id + "/" + action));
    }

    private String state(long id) {
        return db.sql("SELECT status FROM chat_requests WHERE id=?").param(id).query(String.class).single();
    }

    private void assertConversation() {
        long id = db.sql("SELECT id FROM conversations WHERE user_low_id=? AND user_high_id=?")
                .params(a,b).query(Long.class).single();
        assertEquals(List.of(a,b), db.sql("""
                SELECT user_id FROM conversation_participants WHERE conversation_id=? ORDER BY user_id
                """).param(id).query(Long.class).list());
    }

    @Test
    void authenticationRequired() throws Exception {
        mvc.perform(get("/api/blocks")).andExpect(status().isUnauthorized());
        mvc.perform(post(ROOT + "/1/accept")).andExpect(status().isUnauthorized());
        mvc.perform(get(ROOT + "/received")).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidTargets() throws Exception {
        send(a, a).andExpect(status().isBadRequest());
        send(a, 0).andExpect(status().isBadRequest());
        send(a, Long.MAX_VALUE).andExpect(status().isNotFound());
        act(a, Long.MAX_VALUE, "reject").andExpect(status().isNotFound());
        as(a, post("/api/blocks/" + a)).andExpect(status().isBadRequest());
        as(a, post("/api/blocks/" + Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @Test
    void blocksAreDirectionalAndPreventSendingEitherWay() throws Exception {
        String path = "/api/blocks/";
        as(a, post(path + b)).andExpect(status().isNoContent());
        as(a, post(path + b)).andExpect(status().isNoContent());
        as(a, get("/api/blocks")).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(b));
        as(b, get("/api/blocks")).andExpect(jsonPath("$").isEmpty());
        send(a, b).andExpect(status().isForbidden());
        send(b, a).andExpect(status().isForbidden());
        as(b, post(path + a)).andExpect(status().isNoContent());
        as(a, delete(path + b)).andExpect(status().isNoContent());
        send(a, b).andExpect(status().isForbidden());
        as(b, delete(path + a)).andExpect(status().isNoContent());
        pending(a,b);
    }

    @Test
    void lateBlockPreventsAcceptance() throws Exception {
        long id = pending(a,b);
        as(a, post("/api/blocks/" + b)).andExpect(status().isNoContent());
        act(b,id,"accept").andExpect(status().isForbidden());
        assertEquals("PENDING", state(id));
        act(b,id,"reject").andExpect(status().isOk());
    }

    @Test
    void inboxAndOutboxAreScopedAndDuplicatesAreExplained() throws Exception {
        long id = pending(a,b);
        pending(c,a);
        as(a, get(ROOT + "/sent")).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        as(b, get(ROOT + "/received")).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].senderId").value(a));
        as(c, get(ROOT + "/received")).andExpect(jsonPath("$").isEmpty());
        send(a,b).andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("pending")));
        send(b,a).andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("sent you")));
        assertEquals("PENDING", state(id));
    }

    @Test
    void onlyReceiverMayAcceptOrRejectAndOnlySenderMayCancel() throws Exception {
        long id = pending(a,b);
        for (long unauthorized : List.of(a,c)) {
            act(unauthorized,id,"accept").andExpect(status().isForbidden());
            act(unauthorized,id,"reject").andExpect(status().isForbidden());
        }
        act(b,id,"cancel").andExpect(status().isForbidden());
        act(c,id,"cancel").andExpect(status().isForbidden());
        assertEquals("PENDING", state(id));
        act(a,id,"cancel").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        act(b,id,"accept").andExpect(status().isConflict());
        pending(a,b);
    }

    @Test
    void latestRejectorCanRequestBackEvenAfterAnEarlierRejection() throws Exception {
        act(a, pending(b,a), "reject").andExpect(status().isOk());
        as(b, get(ROOT + "/sent")).andExpect(jsonPath("$[0].retryAt").isNotEmpty());

        act(b, pending(a,b), "reject").andExpect(status().isOk());
        as(a, get(ROOT + "/sent")).andExpect(jsonPath("$[0].retryAt").isNotEmpty());
        as(b, get(ROOT + "/sent")).andExpect(jsonPath("$[0].retryAt").doesNotExist());
        send(a,b).andExpect(status().isConflict());
        long reverse = pending(b,a);
        act(a, reverse, "accept").andExpect(status().isOk());
        assertConversation();
        as(a, get(ROOT + "/sent")).andExpect(jsonPath("$[0].retryAt").doesNotExist());
        as(b, get(ROOT + "/sent")).andExpect(jsonPath("$[0].retryAt").doesNotExist())
                .andExpect(jsonPath("$[1].retryAt").doesNotExist());
    }

    @Test
    void rejectionOnlyDelaysOriginalSenderFromDecisionTime() throws Exception {
        long id = pending(a,b);
        db.sql("UPDATE chat_requests SET created_at=now()-interval '9 days' WHERE id=?").param(id).update();
        act(b,id,"reject").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        send(a,b).andExpect(status().isConflict());
        as(a, get(ROOT + "/sent")).andExpect(jsonPath("$[0].retryAt").isNotEmpty());
        long reverse = pending(b,a);
        act(b,reverse,"cancel").andExpect(status().isOk());
        db.sql("UPDATE chat_requests SET updated_at=now()-interval '23 hours' WHERE id=?").param(id).update();
        send(a,b).andExpect(status().isConflict());
        db.sql("UPDATE chat_requests SET updated_at=now()-interval '24 hours 1 minute' WHERE id=?").param(id).update();
        pending(a,b);
    }

    @Test
    void acceptCreatesExactlyOneCanonicalConversationAndTwoMembers() throws Exception {
        long id = pending(b,a);
        act(a,id,"accept").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"));
        assertConversation();
        act(a,id,"reject").andExpect(status().isConflict());
        act(b,id,"cancel").andExpect(status().isConflict());
        send(a,b).andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("conversation")));
        send(b,a).andExpect(status().isConflict());
    }

    @Test
    void conversationUniqueViolationRollsBackAcceptedStatus() throws Exception {
        long id = pending(a,b);
        db.sql("INSERT INTO conversations(user_low_id,user_high_id) VALUES (?,?)").params(a,b).update();
        act(b,id,"accept").andExpect(status().isConflict());
        assertEquals("PENDING", state(id));
        assertEquals(0, db.sql("""
                SELECT count(*) FROM conversation_participants WHERE user_id IN (?,?)
                """).params(a,b).query(Integer.class).single());
    }

    private List<Integer> race(Callable<ResultActions> first, Callable<ResultActions> second) throws Exception {
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futures = List.of(first, second).stream().map(call -> pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return call.call().andReturn().getResponse().getStatus();
            })).toList();
            int left = futures.get(0).get(20, TimeUnit.SECONDS);
            int right = futures.get(1).get(20, TimeUnit.SECONDS);
            return List.of(Math.min(left, right), Math.max(left, right));
        }
    }

    @Test
    void concurrentDuplicatesProduceOnePendingRequest() throws Exception {
        assertEquals(List.of(201,409), race(() -> send(a,b), () -> send(a,b)));
        assertEquals(List.of(201,409), race(() -> send(a,c), () -> send(c,a)));
        assertEquals(2, db.sql("""
                SELECT count(*) FROM chat_requests WHERE status='PENDING' AND (sender_id=? OR receiver_id=?)
                """).params(a,a).query(Integer.class).single());
    }

    @Test
    void concurrentAcceptsProduceOneConversation() throws Exception {
        long id = pending(a,b);
        assertEquals(List.of(200,409), race(() -> act(b,id,"accept"), () -> act(b,id,"accept")));
        assertConversation();
    }
}
