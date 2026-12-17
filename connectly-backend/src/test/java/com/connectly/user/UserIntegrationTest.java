package com.connectly.user;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
@AutoConfigureMockMvc(print = MockMvcPrint.NONE, printOnlyOnFailure = false)
class UserIntegrationTest {
    private final MockMvc mvc;
    private final JdbcClient db;
    private final JwtEncoder encoder;
    private final String key = "find" + UUID.randomUUID().toString().substring(0, 8);
    private String bearer;
    private long me;
    private long other;

    @Autowired
    UserIntegrationTest(MockMvc mvc, JdbcClient db, JwtEncoder encoder) {
        this.mvc = mvc;
        this.db = db;
        this.encoder = encoder;
    }

    private long user(String name) {
        return db.sql("""
                INSERT INTO users(username,email,password_hash,display_name)
                VALUES (?, ?, 'test-only', ?) RETURNING id
                """).params(name, name + "@example.test", name).query(Long.class).single();
    }

    @BeforeEach
    void setup() {
        me = user("a" + key);
        other = user("b" + key + "_abc");
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("connectly").subject(Long.toString(me))
                .issuedAt(now).expiresAt(now.plusSeconds(900)).build();
        bearer = "Bearer " + encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private ResultActions search(String q, int page, int size) throws Exception {
        return mvc.perform(get("/api/users/search").header("Authorization", bearer)
                .param("q", q).param("page", String.valueOf(page)).param("size", String.valueOf(size)));
    }

    @Test
    void profilesOnlyReturnPublicFields() throws Exception {
        for (String path : new String[]{"me", Long.toString(other)}) {
            mvc.perform(get("/api/users/" + path).header("Authorization", bearer))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(path.equals("me") ? me : other))
                    .andExpect(jsonPath("$.email").doesNotHaveJsonPath())
                    .andExpect(jsonPath("$.passwordHash").doesNotHaveJsonPath());
        }
        mvc.perform(get("/api/users/" + Long.MAX_VALUE).header("Authorization", bearer))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateOnlyOwnProfile() throws Exception {
        mvc.perform(put("/api/users/me").header("Authorization", bearer).contentType("application/json")
                .content("""
                        {"displayName":" Updated ","profileImage":"images/one","bio":"Hello"}
                        """)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(me))
                .andExpect(jsonPath("$.email").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.passwordHash").doesNotHaveJsonPath());
        mvc.perform(get("/api/users/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.displayName").value("Updated"))
                .andExpect(jsonPath("$.profileImage").value("images/one"))
                .andExpect(jsonPath("$.bio").value("Hello"));
        assertEquals("b" + key + "_abc", db.sql("SELECT display_name FROM users WHERE id=?")
                .param(other).query(String.class).single());
        mvc.perform(put("/api/users/me").header("Authorization", bearer).contentType("application/json")
                .content("{\"displayName\":\"Only name\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").isEmpty()).andExpect(jsonPath("$.profileImage").isEmpty());
    }

    @Test
    void usernameRemainsUniqueAfterEditing() throws Exception {
        mvc.perform(put("/api/users/me").header("Authorization", bearer).contentType("application/json")
                .content("""
                    {"displayName":"Updated","username":"b%s_abc"}
                    """.formatted(key))).andExpect(status().isConflict());
    }

    @Test
    void changedNameAndPhotoAppearInSearchAndExistingChat() throws Exception {
        long chat = db.sql("INSERT INTO conversations(user_low_id,user_high_id) VALUES (?,?) RETURNING id")
                .params(me, other).query(Long.class).single();
        db.sql("INSERT INTO conversation_participants(conversation_id,user_id) VALUES (?,?), (?,?)")
                .params(chat, me, chat, other).update();
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(32, 32, 1), "jpeg", bytes);
        String image = java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
        mvc.perform(put("/api/users/me").header("Authorization", bearer).contentType("application/json")
                .content("""
                    {"displayName":"Updated","username":"new%s","profileImage":"data:image/jpeg;base64,%s"}
                    """.formatted(key, image))).andExpect(status().isOk());
        String photo = db.sql("SELECT profile_image FROM users WHERE id=?").param(me).query(String.class).single();
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("connectly").subject(Long.toString(other))
                .issuedAt(now).expiresAt(now.plusSeconds(900)).build();
        bearer = "Bearer " + encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        search("new" + key, 0, 12).andExpect(jsonPath("$.content[0].profileImage").value(photo));
        mvc.perform(get("/api/conversations/" + chat).header("Authorization", bearer))
                .andExpect(jsonPath("$.peer.username").value("new" + key))
                .andExpect(jsonPath("$.peer.profileImage").value(photo));
        mvc.perform(get("/api/users/" + me + "/photo").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
        mvc.perform(put("/api/users/me").header("Authorization", bearer).contentType("application/json")
                .content("""
                    {"displayName":"Other","profileImage":"%s"}
                    """.formatted(photo))).andExpect(status().isBadRequest());
    }

    @Test
    void invalidUpdateAndSearch() throws Exception {
        mvc.perform(put("/api/users/me").header("Authorization", bearer).contentType("application/json")
                .content("{\"displayName\":\" \"}")).andExpect(status().isBadRequest());
        search(" ", 0, 20).andExpect(status().isBadRequest());
        search(key, -1, 20).andExpect(status().isBadRequest());
        search(key, 0, 0).andExpect(status().isBadRequest());
    }

    @Test
    void partialCaseInsensitiveResultsExcludeCallerAndBlockersBeforePagination() throws Exception {
        long hidden = user("aa" + key);
        db.sql("INSERT INTO user_blocks(blocker_id,blocked_id) VALUES (?,?)").params(hidden, me).update();
        long last = user("z" + key);
        search(key.toUpperCase(java.util.Locale.ROOT), 0, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(other))
                .andExpect(jsonPath("$.content[0].email").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.content[0].passwordHash").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.hasNext").value(true));
        search(key, 1, 1).andExpect(jsonPath("$.content[0].id").value(last))
                .andExpect(jsonPath("$.hasNext").value(false));
        search(key, 2, 1).andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void pageSizeIsCapped() throws Exception {
        for (int i = 0; i < 50; i++) {
            user("c" + key + i);
        }
        search(key, 0, 10000).andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.content.length()").value(50)).andExpect(jsonPath("$.hasNext").value(true));
    }

    @Test
    void wildcardAndEscapeCharactersAreLiteral() throws Exception {
        user("c" + key + "xabc");
        search(key + "_abc", 0, 20).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(other));
        for (String q : new String[]{"%", key + "%", key + "!_abc", key + "!", "' OR 1=1 --"}) {
            search(q, 0, 20).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        }
    }

    @Test
    void authenticationRequired() throws Exception {
        mvc.perform(put("/api/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/" + other)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/search").param("q", key)).andExpect(status().isUnauthorized());
    }
}
