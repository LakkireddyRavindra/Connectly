package com.connectly.message.service;

import com.connectly.conversation.service.ChatChanges;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExpiredMessages {
    private final JdbcClient db;
    private final ChatChanges changes;

    public ExpiredMessages(JdbcClient db, ChatChanges changes) {
        this.db = db;
        this.changes = changes;
    }

    @Scheduled(initialDelayString = "PT10S", fixedDelayString = "PT30S")
    @Transactional
    public void clean() {
        // Keep the deduplication key, but erase content and detach media for orphan cleanup.
        db.sql("""
                WITH due AS (
                    SELECT id FROM messages
                    WHERE expires_at <= statement_timestamp() AND deleted_at IS NULL
                    ORDER BY expires_at LIMIT 1000 FOR UPDATE SKIP LOCKED
                ), erased AS (
                    UPDATE messages SET content = NULL, deleted_at = clock_timestamp()
                    WHERE id IN (SELECT id FROM due)
                    RETURNING id, conversation_id
                ), detached AS (
                    DELETE FROM message_attachments WHERE message_id IN (SELECT id FROM erased)
                )
                UPDATE conversation_participants SET history_version = history_version + 1
                WHERE conversation_id IN (SELECT conversation_id FROM erased)
                RETURNING user_id, conversation_id
                """).query((rs, row) -> new ChatChanges.Change(rs.getLong(1), rs.getLong(2)))
                .list().forEach(c -> changes.refresh(c.conversationId(), c.user()));
    }
}
