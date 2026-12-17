package com.connectly.user.repository;

import com.connectly.user.dto.UserProfile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.Pageable;
import java.util.List;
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
                RETURNING id, username, display_name, profile_image, bio
                """).params(username, email, hash, displayName).query(UserProfile.class).optional();
    }

    public boolean lockPair(long a, long b) {
        // Every participating transaction takes the user locks in the same order.
        return db.sql("SELECT id FROM users WHERE id IN (?, ?) ORDER BY id FOR UPDATE")
                .params(a, b).query(Long.class).list().size() == 2;
    }

    public Optional<UserProfile> find(long id) {
        return db.sql("""
                SELECT id, username, display_name, profile_image, bio FROM users WHERE id = ?
                """).param(id).query(UserProfile.class).optional();
    }

    public Optional<UserProfile> update(long id, String username, String name, String image, String bio) {
        return db.sql("""
                UPDATE users SET username = coalesce(?, username), display_name = ?,
                    profile_image = ?, bio = ?, updated_at = now()
                WHERE id = ?
                RETURNING id, username, display_name, profile_image, bio
                """).param(username).param(name).param(image).param(bio).param(id).query(UserProfile.class).optional();
    }

    public List<UserProfile> search(long caller, String query, Pageable page) {
        String literal = query.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return db.sql("""
                SELECT id, username, display_name, profile_image, bio FROM users u
                WHERE lower(username) LIKE lower(?) ESCAPE '!'
                  AND id <> ?
                  AND NOT EXISTS (
                      SELECT 1 FROM user_blocks WHERE blocked_id = ? AND blocker_id = u.id
                  )
                ORDER BY lower(username), id
                LIMIT ? OFFSET ?
                """).params("%" + literal + "%", caller, caller, page.getPageSize() + 1, page.getOffset())
                .query(UserProfile.class).list();
    }

    public record Credentials(long id, String passwordHash) {}

    public Optional<Credentials> credentials(String username) {
        return db.sql("SELECT id, password_hash FROM users WHERE lower(username) = lower(?)")
                .param(username).query(Credentials.class).optional();
    }
}
