package com.connectly.chatrequest.repository;

import com.connectly.chatrequest.dto.ChatRequestView;
import com.connectly.chatrequest.dto.ChatRequestView.Status;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ChatRequestRepository {
    private static final RowMapper<ChatRequestView> ROW = (rs, row) -> new ChatRequestView(
            rs.getLong("id"), rs.getLong("sender_id"), rs.getLong("receiver_id"),
            Status.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final JdbcClient db;

    public ChatRequestRepository(JdbcClient db) {
        this.db = db;
    }

    public Optional<ChatRequestView> find(long id) {
        return db.sql("SELECT * FROM chat_requests WHERE id = ?").param(id).query(ROW).optional();
    }

    public Optional<Long> pendingSender(long a, long b) {
        return db.sql("""
                SELECT sender_id FROM chat_requests WHERE status = 'PENDING'
                AND least(sender_id, receiver_id) = ? AND greatest(sender_id, receiver_id) = ?
                """).params(Math.min(a, b), Math.max(a, b)).query(Long.class).optional();
    }

    // Only the sender of the most recently rejected request in a pair waits.
    private static final String LATEST_REJECTION = """
            r.status = 'REJECTED' AND NOT EXISTS (
                SELECT 1 FROM chat_requests newer
                WHERE newer.status = 'REJECTED'
                  AND least(newer.sender_id, newer.receiver_id) = least(r.sender_id, r.receiver_id)
                  AND greatest(newer.sender_id, newer.receiver_id) = greatest(r.sender_id, r.receiver_id)
                  AND (newer.updated_at, newer.id) > (r.updated_at, r.id)
            )
            """;

    public Optional<Instant> lastRejection(long sender, long receiver) {
        return db.sql("""
                SELECT r.updated_at FROM chat_requests r
                WHERE r.sender_id = ? AND r.receiver_id = ? AND
                """ + LATEST_REJECTION).params(sender, receiver)
                .query((rs, row) -> rs.getTimestamp(1).toInstant()).optional();
    }

    public ChatRequestView insert(long sender, long receiver) {
        return db.sql("INSERT INTO chat_requests(sender_id, receiver_id) VALUES (?, ?) RETURNING *")
                .params(sender, receiver).query(ROW).single();
    }

    public Optional<ChatRequestView> transition(long id, Status status) {
        return db.sql("""
                UPDATE chat_requests SET status = ?, updated_at = clock_timestamp()
                WHERE id = ? AND status = 'PENDING' RETURNING *
                """).params(status.name(), id).query(ROW).optional();
    }

    public List<ChatRequestView> received(long user) {
        return db.sql("SELECT * FROM chat_requests WHERE receiver_id = ? ORDER BY id DESC")
                .param(user).query(ROW).list();
    }

    public List<ChatRequestView> sent(long user, Duration cooldown) {
        return db.sql("SELECT r.*, (" + LATEST_REJECTION + """
                ) AND NOT EXISTS (
                    SELECT 1 FROM conversations c
                    WHERE c.user_low_id = least(r.sender_id, r.receiver_id)
                      AND c.user_high_id = greatest(r.sender_id, r.receiver_id)
                ) AS show_cooldown
                FROM chat_requests r WHERE r.sender_id = ? ORDER BY r.id DESC
                """)
                .param(user).query((rs, row) -> {
                    var item = ROW.mapRow(rs, row);
                    return rs.getBoolean("show_cooldown")
                            ? item.withRetryAt(item.updatedAt().plus(cooldown)) : item;
                }).list();
    }
}
