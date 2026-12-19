package com.connectly.auth;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE, printOnlyOnFailure = false)
class AuthIntegrationTest {
    private final MockMvc mvc;
    private final JsonMapper mapper;
    private final JdbcClient db;
    private final JwtEncoder encoder;
    private final String name = "test_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    private final String email = name + "@example.test";
    private final String address = UUID.randomUUID().toString();

    @Autowired
    AuthIntegrationTest(MockMvc mvc, JsonMapper mapper, JdbcClient db, JwtEncoder encoder) {
        this.mvc = mvc;
        this.mapper = mapper;
        this.db = db;
        this.encoder = encoder;
    }

    @AfterEach
    void cleanup() {
        db.sql("DELETE FROM users WHERE username IN (?, ?)").params(name, name + "b").update();
    }

    private ResultActions submit(String path, String json) throws Exception {
        return mvc.perform(post("/api/auth/" + path).contentType("application/json").content(json)
                .with(request -> { request.setRemoteAddr(address); return request; }));
    }

    private ResultActions register(String username, String mail) throws Exception {
        return submit("register", """
                {"username":"%s","email":"%s","password":"sample-pass"}
                """.formatted(username, mail));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode login() throws Exception {
        return body(submit("login", """
                {"username":"%s","password":"sample-pass"}
                """.formatted(name)).andExpect(status().isOk()));
    }

    private JsonNode start() throws Exception {
        register(name, email).andExpect(status().isCreated());
        return login();
    }

    private ResultActions token(String path, JsonNode pair) throws Exception {
        return submit(path, "{\"refreshToken\":\"" + pair.get("refreshToken").asString() + "\"}");
    }

    @Test
    void registerAndReadProfile() throws Exception {
        register(name, email).andExpect(status().isCreated()).andExpect(jsonPath("$.passwordHash").doesNotExist());
        var pair = login();
        assertEquals(900, pair.get("expiresIn").asInt());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + pair.get("accessToken").asString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(name))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        assertTrue(db.sql("""
                SELECT password_hash LIKE '$2%' AND length(token_hash) = 64 AND token_hash <> ?
                FROM users JOIN refresh_tokens ON users.id = user_id WHERE username = ?
                """).params(pair.get("refreshToken").asString(), name).query(Boolean.class).single());
    }

    @Test
    void duplicateUsername() throws Exception {
        register(name, email).andExpect(status().isCreated());
        register(name, "other" + email).andExpect(status().isConflict());
    }

    @Test
    void duplicateEmailIgnoringCase() throws Exception {
        register(name, email).andExpect(status().isCreated());
        register(name + "b", email.toUpperCase(java.util.Locale.ROOT)).andExpect(status().isConflict());
    }

    @Test
    void invalidInput() throws Exception {
        register("X!", email).andExpect(status().isBadRequest());
        register(name, "invalid").andExpect(status().isBadRequest());
        submit("register", """
                {"username":"%s","email":"%s","password":"short"}
                """.formatted(name, email)).andExpect(status().isBadRequest());
    }

    @Test
    void wrongPasswordAndUnknownUserLookIdentical() throws Exception {
        register(name, email).andExpect(status().isCreated());
        for (String username : java.util.List.of(name, name + "b")) {
            submit("login", """
                    {"username":"%s","password":"incorrect"}
                    """.formatted(username)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid credentials."));
        }
    }

    @Test
    void noToken() throws Exception {
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void expiredToken() throws Exception {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("connectly").subject("1")
                .issuedAt(now.minusSeconds(901)).expiresAt(now.minusSeconds(1)).build();
        var jwt = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + jwt.getTokenValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rotation() throws Exception {
        var first = start();
        var next = body(token("refresh", first).andExpect(status().isOk()));
        assertFalse(first.get("refreshToken").equals(next.get("refreshToken")));
        token("refresh", next).andExpect(status().isOk());
    }

    @Test
    void replayRevokesDescendantsOnlyInThatFamily() throws Exception {
        var first = start();
        var independent = login();
        var second = body(token("refresh", first).andExpect(status().isOk()));
        var third = body(token("refresh", second).andExpect(status().isOk()));
        token("refresh", first).andExpect(status().isUnauthorized());
        token("refresh", third).andExpect(status().isUnauthorized());
        token("refresh", independent).andExpect(status().isOk());
    }

    @Test
    void logoutRevokesRefresh() throws Exception {
        var pair = start();
        token("logout", pair).andExpect(status().isNoContent());
        token("refresh", pair).andExpect(status().isUnauthorized());
    }
}
