package com.connectly.auth.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class RefreshTokenRepository {
    private final JdbcClient db;

    public RefreshTokenRepository(JdbcClient db) {
        this.db = db;
    }

    public record Session(long userId, UUID familyId, boolean revoked, boolean expired) {}

    public void insert(long userId, UUID family, String hash) {
        db.sql("""
                INSERT INTO refresh_tokens (user_id, family_id, token_hash, expires_at)
                VALUES (?, ?, ?, now() + interval '30 days')
                """).params(userId, family, hash).update();
    }

    public Optional<Session> lockSession(String hash) {
        // Lock the same root for every generation, then read a fresh READ COMMITTED snapshot.
        var root = db.sql("""
                SELECT id FROM refresh_tokens WHERE family_id =
                    (SELECT family_id FROM refresh_tokens WHERE token_hash = ?)
                ORDER BY id LIMIT 1 FOR UPDATE
                """).param(hash).query(Long.class).optional();
        if (root.isEmpty()) {
            return Optional.empty();
        }
        return db.sql("""
                SELECT user_id, family_id, revoked_at IS NOT NULL AS revoked,
                       expires_at <= clock_timestamp() AS expired
                FROM refresh_tokens WHERE token_hash = ?
                """).param(hash).query(Session.class).optional();
    }

    public void revoke(UUID family) {
        db.sql("UPDATE refresh_tokens SET revoked_at = now() WHERE family_id = ? AND revoked_at IS NULL")
                .param(family).update();
    }
}
