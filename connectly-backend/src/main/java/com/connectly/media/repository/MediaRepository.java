package com.connectly.media.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MediaRepository {
    public record Stored(long conversationId, UUID key, String mime) {}

    private final JdbcClient db;

    public MediaRepository(JdbcClient db) {
        this.db = db;
    }

    public long attach(long messageId, UUID key, String name, String mime, long size) {
        return db.sql("""
                INSERT INTO message_attachments(message_id, storage_key, file_name, mime_type, file_size)
                VALUES (?, ?, ?, ?, ?) RETURNING id
                """).params(messageId, key.toString(), name, mime, size).query(Long.class).single();
    }

    public Optional<Stored> find(long id, long caller) {
        return db.sql("""
                SELECT m.conversation_id, a.storage_key, a.mime_type FROM message_attachments a
                JOIN visible_messages m ON m.id = a.message_id WHERE a.id = ? AND m.viewer_id = ? AND m.deleted_at IS NULL
                """).params(id, caller).query((rs, row) -> new Stored(rs.getLong(1),
                        UUID.fromString(rs.getString(2)), rs.getString(3))).optional();
    }

    public boolean referenced(UUID key) {
        return db.sql("""
                SELECT EXISTS (SELECT 1 FROM message_attachments WHERE storage_key = ?)
                    OR EXISTS (SELECT 1 FROM users WHERE profile_image = ?)
                """).params(key.toString(), "avatar:" + key).query(Boolean.class).single();
    }
}
