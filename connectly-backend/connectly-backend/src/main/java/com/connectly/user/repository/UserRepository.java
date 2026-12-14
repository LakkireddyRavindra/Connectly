package com.connectly.user.repository;

import com.connectly.user.dto.UserProfile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public class UserRepository {
    private final JdbcClient db;

    public UserRepository(JdbcClient db) {
        this.db = db;
    }

    public Optional<UserProfile> insert(String username, String email, String hash, String displayName) {
        return db.sql("""
                INSERT INTO users (username, email, password_hash, display_name)
                VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING
                RETURNING id, username, email, display_name, profile_image, bio
                """).params(username, email, hash, displayName).query(UserProfile.class).optional();
    }

    public Optional<UserProfile> find(long id) {
        return db.sql("""
                SELECT id, username, email, display_name, profile_image, bio FROM users WHERE id = ?
                """).param(id).query(UserProfile.class).optional();
    }

    public record Credentials(long id, String passwordHash) {}

    public Optional<Credentials> credentials(String username) {
        return db.sql("SELECT id, password_hash FROM users WHERE lower(username) = lower(?)")
                .param(username).query(Credentials.class).optional();
    }
}
