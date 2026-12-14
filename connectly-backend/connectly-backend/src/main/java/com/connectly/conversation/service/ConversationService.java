package com.connectly.conversation.service;

import com.connectly.conversation.repository.ConversationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationService {
    private final ConversationRepository conversations;

    public ConversationService(ConversationRepository conversations) {
        this.conversations = conversations;
    }

    public boolean existsBetween(long a, long b) {
        return conversations.exists(Math.min(a, b), Math.max(a, b));
    }

    @Transactional
    public long createDirect(long a, long b) {
        long id = conversations.insert(Math.min(a, b), Math.max(a, b));
        conversations.addParticipants(id, a, b);
        return id;
    }
}
