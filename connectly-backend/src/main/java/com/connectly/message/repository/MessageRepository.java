package com.connectly.message.repository;

import com.connectly.message.dto.ChatDtos.Send;
import com.connectly.message.dto.ChatDtos.Text;
import java.util.Optional;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MessageRepository {
    private static final RowMapper<Text> TEXT = (rs, row) -> new Text(rs.getLong("id"),
            rs.getLong("conversation_id"), rs.getLong("sender_id"), rs.getString("client_message_id"),
            rs.getString("content"), rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("expires_at") == null ? null : rs.getTimestamp("expires_at").toInstant());
    private final JdbcClient db;

    public MessageRepository(JdbcClient db) {
        this.db = db;
    }

    public Optional<Text> insert(long sender, Send input) {
        return db.sql("""
                INSERT INTO messages(conversation_id, sender_id, client_message_id, message_type, content)
                VALUES (?, ?, ?, 'TEXT', ?)
                ON CONFLICT (conversation_id, sender_id, client_message_id) DO NOTHING RETURNING *
                """).params(input.conversationId(), sender, input.clientMessageId(), input.content())
                .query(TEXT).optional();
    }

    public Text existing(long sender, Send input) {
        return db.sql("""
                SELECT * FROM messages WHERE conversation_id = ? AND sender_id = ? AND client_message_id = ?
                """).params(input.conversationId(), sender, input.clientMessageId()).query(TEXT).single();
    }

    public record MediaTime(long id, java.time.Instant createdAt, java.time.Instant expiresAt) {}

    public MediaTime insertMedia(long conversationId, long sender, String type, String clientId) {
        return db.sql("""
                INSERT INTO messages(conversation_id, sender_id, client_message_id, message_type)
                VALUES (?, ?, ?, ?) RETURNING id, created_at, expires_at
                """).params(conversationId, sender, clientId, type).query(MediaTime.class).single();
    }

    public void addReceipt(long message, long recipient) {
        db.sql("INSERT INTO message_receipts(message_id, user_id) VALUES (?, ?)")
                .params(message, recipient).update();
    }

    public Optional<Long> receiptConversation(long message, long recipient) {
        return db.sql("""
                SELECT m.conversation_id FROM messages m JOIN message_receipts r ON r.message_id = m.id
                WHERE m.id = ? AND r.user_id = ? AND m.sender_id <> r.user_id
                """).params(message, recipient).query(Long.class).optional();
    }

    public boolean contains(long conversation, long message) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM messages WHERE conversation_id = ? AND id = ?)")
                .params(conversation, message).query(Boolean.class).single();
    }

    public int readThrough(long conversation, long recipient, long upTo) {
        // Include older messages without receipt rows, consistent with the unread query.
        return db.sql("""
                INSERT INTO message_receipts AS r (message_id, user_id, delivered_at, read_at)
                SELECT m.id, ?, statement_timestamp(), statement_timestamp()
                FROM messages m
                LEFT JOIN message_receipts old ON old.message_id = m.id AND old.user_id = ?
                WHERE m.conversation_id = ? AND m.sender_id <> ? AND m.id <= ? AND old.read_at IS NULL
                ORDER BY m.id
                ON CONFLICT (message_id, user_id) DO UPDATE
                SET delivered_at = coalesce(r.delivered_at, excluded.delivered_at),
                    read_at = greatest(r.delivered_at, excluded.read_at)
                WHERE r.read_at IS NULL
                """).params(recipient, recipient, conversation, recipient, upTo).update();
    }

    public boolean markDelivered(long message, long recipient) {
        return db.sql("""
                UPDATE message_receipts SET delivered_at = clock_timestamp()
                WHERE message_id = ? AND user_id = ? AND delivered_at IS NULL
                """).params(message, recipient).update() == 1;
    }
}
