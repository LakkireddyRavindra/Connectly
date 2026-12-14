package com.connectly.conversation.service;

import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.conversation.dto.ConversationView;
import com.connectly.conversation.dto.MessagePage;
import com.connectly.conversation.repository.ConversationRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationService {
    private final ConversationRepository conversations;

    public ConversationService(ConversationRepository conversations) {
        this.conversations = conversations;
    }

    // Other modules must call this before accessing resources by conversation ID.
    public void assertMember(long conversationId, long userId) {
        if (!conversations.isMember(conversationId, userId)) {
            throw new ResourceNotFoundException("Conversation unavailable");
        }
    }

    public List<ConversationView> list(long userId) {
        return conversations.list(userId);
    }

    @Transactional(readOnly = true)
    public ConversationView detail(long conversationId, long userId) {
        assertMember(conversationId, userId);
        return conversations.detail(conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation unavailable"));
    }

    @Transactional(readOnly = true)
    public MessagePage messages(long conversationId, long userId, Long beforeId, int limit) {
        assertMember(conversationId, userId);
        var rows = conversations.history(conversationId, userId, beforeId, limit + 1);
        boolean hasNext = rows.size() > limit;
        var content = hasNext ? List.copyOf(rows.subList(0, limit)) : rows;
        return new MessagePage(content, hasNext ? content.getLast().id() : null, hasNext);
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
