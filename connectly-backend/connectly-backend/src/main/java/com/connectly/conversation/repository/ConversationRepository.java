package com.connectly.conversation.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ConversationRepository {
    private final JdbcClient db;

    public ConversationRepository(JdbcClient db) {
        this.db = db;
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
