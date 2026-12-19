package com.connectly.conversation.repository;

import com.connectly.conversation.dto.ConversationView;
import com.connectly.conversation.dto.ConversationView.Peer;
import com.connectly.conversation.dto.ConversationView.Preview;
import com.connectly.conversation.dto.MessageView;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ConversationRepository {
    private static final String SUMMARY = """
            SELECT c.id, c.conversation_type, c.created_at, c.disappearing_seconds, peer.id AS peer_id,
                   peer.username, peer.display_name, peer.profile_image, mine.peer_nickname, mine.history_version,
                   EXISTS (SELECT 1 FROM user_blocks WHERE blocker_id = mine.user_id AND blocked_id = peer.id) AS blocked_by_me,
                   EXISTS (SELECT 1 FROM user_blocks WHERE blocker_id = peer.id AND blocked_id = mine.user_id) AS blocked_me,
                   latest.id AS message_id, latest.sender_id, latest.message_type,
                   latest.preview, latest.created_at AS message_time, unread.total
            FROM conversation_participants mine
            JOIN conversations c ON c.id = mine.conversation_id
            JOIN users peer ON peer.id = CASE WHEN c.user_low_id = mine.user_id
                                              THEN c.user_high_id ELSE c.user_low_id END
            LEFT JOIN LATERAL (
                SELECT m.id, m.sender_id, CASE WHEN m.deleted_at IS NULL THEN m.message_type ELSE 'DELETED' END AS message_type,
                       left(m.content, 120) AS preview, m.created_at
                FROM visible_messages m WHERE m.conversation_id = c.id AND m.viewer_id = mine.user_id
                ORDER BY m.id DESC LIMIT 1
            ) latest ON true
            CROSS JOIN LATERAL (
                SELECT count(*) AS total FROM visible_messages m
                LEFT JOIN message_receipts r ON r.message_id = m.id AND r.user_id = mine.user_id
                WHERE m.conversation_id = c.id AND m.sender_id <> mine.user_id AND r.read_at IS NULL
                  AND m.viewer_id = mine.user_id AND m.deleted_at IS NULL
            ) unread
            WHERE mine.user_id = ?
            """;

    private static final RowMapper<ConversationView> VIEW = (rs, row) -> {
        var peer = new Peer(rs.getLong("peer_id"), rs.getString("username"),
                rs.getString("display_name"), rs.getString("profile_image"), rs.getString("peer_nickname"));
        Long messageId = rs.getObject("message_id", Long.class);
        var preview = messageId == null ? null : new Preview(messageId, rs.getLong("sender_id"),
                rs.getString("message_type"), rs.getString("preview"), rs.getTimestamp("message_time").toInstant());
        return new ConversationView(rs.getLong("id"), rs.getString("conversation_type"),
                rs.getTimestamp("created_at").toInstant(), peer, preview, rs.getLong("total"),
                rs.getBoolean("blocked_by_me"), rs.getBoolean("blocked_me"), rs.getLong("history_version"), rs.getInt("disappearing_seconds"));
    };

    private final JdbcClient db;

    public ConversationRepository(JdbcClient db) {
        this.db = db;
    }

    public boolean setNickname(long conversationId, long userId, String nickname) {
        return db.sql("""
                UPDATE conversation_participants SET peer_nickname = ?
                WHERE conversation_id = ? AND user_id = ?
                """).params(nickname, conversationId, userId).update() == 1;
    }

    public boolean isMember(long conversationId, long userId) {
        return db.sql("""
                SELECT EXISTS (SELECT 1 FROM conversation_participants WHERE conversation_id = ? AND user_id = ?)
                """).params(conversationId, userId).query(Boolean.class).single();
    }

    public List<ConversationView> list(long userId) {
        return db.sql(SUMMARY + " AND mine.hidden_at IS NULL ORDER BY coalesce(latest.created_at, c.created_at) DESC, c.id DESC")
                .param(userId).query(VIEW).list();
    }

    public record Connection(long id, long peerId) {}

    public List<Connection> connections(long user) {
        return db.sql("""
                SELECT c.id, CASE WHEN c.user_low_id = p.user_id THEN c.user_high_id ELSE c.user_low_id END AS peer_id
                FROM conversation_participants p JOIN conversations c ON c.id = p.conversation_id
                WHERE p.user_id = ?
                """).param(user).query(Connection.class).list();
    }

    public void disappearing(long chat, boolean enabled) {
        db.sql("UPDATE conversations SET disappearing_seconds = ? WHERE id = ?")
                .params(enabled ? 86400 : 0, chat).update();
    }

    public void changeVisibility(long chat, long user, boolean clear, boolean hide) {
        db.sql("""
                UPDATE conversation_participants
                SET hidden_at = CASE WHEN ? THEN clock_timestamp() ELSE NULL END,
                    cleared_through = CASE WHEN ? THEN greatest(cleared_through,
                        (SELECT max(id) FROM messages WHERE conversation_id = ?)) ELSE cleared_through END,
                    history_version = history_version + 1
                WHERE conversation_id = ? AND user_id = ?
                """).params(hide, clear, chat, chat, user).update();
    }

    public Optional<ConversationView> detail(long conversationId, long userId) {
        return db.sql(SUMMARY + " AND c.id = ?").params(userId, conversationId).query(VIEW).optional();
    }

    public List<MessageView> history(long conversationId, long userId, Long beforeId, Long afterId, int count) {
        String range = afterId != null ? " AND m.id > ?" : beforeId != null ? " AND m.id < ?" : "";
        String order = afterId != null ? " ORDER BY m.id ASC LIMIT ?" : " ORDER BY m.id DESC LIMIT ?";
        String sql = """
                SELECT m.id, m.conversation_id, m.sender_id, m.message_type, m.content, m.created_at, m.updated_at, m.edited_at, m.deleted_at, m.expires_at,
                       (SELECT CASE WHEN r.read_at IS NOT NULL THEN 'READ'
                                    WHEN r.delivered_at IS NOT NULL THEN 'DELIVERED' ELSE 'SENT' END
                        FROM message_receipts r WHERE r.message_id = m.id LIMIT 1) AS status,
                       (SELECT a.id FROM message_attachments a WHERE a.message_id = m.id LIMIT 1) AS media_id
                FROM visible_messages m
                WHERE m.viewer_id = ? AND m.conversation_id = ?
                """ + range + order;
        var query = db.sql(sql).params(userId, conversationId);
        if (afterId != null) {
            query.param(afterId);
        } else if (beforeId != null) {
            query.param(beforeId);
        }
        return query.param(count).query((rs, row) -> new MessageView(rs.getLong("id"),
                rs.getLong("conversation_id"), rs.getLong("sender_id"), rs.getString("message_type"),
                rs.getString("content"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getObject("media_id", Long.class), instant(rs, "edited_at"), instant(rs, "deleted_at"),
                instant(rs, "expires_at"), rs.getString("status"))).list();
    }

    private static java.time.Instant instant(java.sql.ResultSet row, String column) throws java.sql.SQLException {
        var value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    public Optional<Long> peer(long conversationId, long userId) {
        return db.sql("""
                SELECT user_id FROM conversation_participants WHERE conversation_id = ? AND user_id <> ?
                """).params(conversationId, userId).query(Long.class).optional();
    }

    public List<Long> presencePeers(long userId) {
        return db.sql("""
                SELECT DISTINCT peer.user_id
                FROM conversation_participants mine
                JOIN conversation_participants peer ON peer.conversation_id = mine.conversation_id
                    AND peer.user_id <> mine.user_id
                WHERE mine.user_id = ?
                  AND EXISTS (
                      SELECT 1 FROM chat_requests r WHERE r.status = 'ACCEPTED'
                      AND (r.sender_id, r.receiver_id) IN
                          ((mine.user_id, peer.user_id), (peer.user_id, mine.user_id))
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM user_blocks b WHERE (b.blocker_id, b.blocked_id) IN
                          ((mine.user_id, peer.user_id), (peer.user_id, mine.user_id))
                  )
                """).param(userId).query(Long.class).list();
    }

    public boolean exists(long low, long high) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM conversations WHERE user_low_id = ? AND user_high_id = ?)")
                .params(low, high).query(Boolean.class).single();
    }

    public long insert(long low, long high) {
        return db.sql("INSERT INTO conversations(user_low_id, user_high_id) VALUES (?, ?) RETURNING id")
                .params(low, high).query(Long.class).single();
    }

    public void addParticipants(long conversation, long a, long b) {
        db.sql("INSERT INTO conversation_participants(conversation_id, user_id) VALUES (?, ?), (?, ?)")
                .params(conversation, a, conversation, b).update();
    }
}
