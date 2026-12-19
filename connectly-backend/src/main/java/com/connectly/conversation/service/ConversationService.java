package com.connectly.conversation.service;

import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.common.exception.RequestFailure;
import org.springframework.http.HttpStatus;
import com.connectly.conversation.dto.ConversationView;
import com.connectly.conversation.dto.MessagePage;
import com.connectly.conversation.repository.ConversationRepository;
import java.util.List;
import com.connectly.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationService {
    private final ConversationRepository conversations;

    private final UserService users;
    private final ChatChanges changes;

    public ConversationService(ConversationRepository conversations, UserService users, ChatChanges changes) {
        this.users = users;
        this.changes = changes;
        this.conversations = conversations;
    }

    // Other modules must call this before accessing resources by conversation ID.
    public void assertMember(long conversationId, long userId) {
        if (!conversations.isMember(conversationId, userId)) {
            throw new ResourceNotFoundException("Conversation unavailable");
        }
    }

    @Transactional
    public ConversationView setNickname(long conversationId, long userId, String nickname) {
        String name = nickname.strip();
        if (!conversations.setNickname(conversationId, userId, name.isEmpty() ? null : name)) {
            throw new ResourceNotFoundException("Conversation unavailable");
        }
        return detail(conversationId, userId);
    }

    @Transactional
    public void disappearing(long chat, long user, boolean enabled) {
        long peer = peerForMember(chat, user);
        users.lockPair(user, peer);
        var current = detail(chat, user);
        if (current.blockedByMe() || current.blockedMe()) {
            throw new RequestFailure(HttpStatus.FORBIDDEN, "Messaging unavailable.");
        }
        conversations.disappearing(chat, enabled);
        changes.refresh(chat, user, peer);
    }

    public enum Visibility { CLEAR, HIDE, DELETE }

    public List<ConversationRepository.Connection> connections(long user) {
        return conversations.connections(user);
    }

    @Transactional
    public void visibility(long chat, long user, Visibility action) {
        users.lockPair(user, peerForMember(chat, user));
        conversations.changeVisibility(chat, user, action != Visibility.HIDE, action != Visibility.CLEAR);
        changes.refresh(chat, user);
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
    public MessagePage messages(long conversationId, long userId, Long beforeId, Long afterId, int limit) {
        assertMember(conversationId, userId);
        if (beforeId != null && afterId != null) {
            throw new RequestFailure(HttpStatus.BAD_REQUEST, "Use only one message cursor.");
        }
        var rows = conversations.history(conversationId, userId, beforeId, afterId, limit + 1);
        boolean hasNext = rows.size() > limit;
        var content = hasNext ? List.copyOf(rows.subList(0, limit)) : rows;
        Long nextBefore = afterId == null && hasNext ? content.getLast().id() : null;
        Long nextAfter = afterId != null && !content.isEmpty() ? content.getLast().id() : null;
        return new MessagePage(content, nextBefore, nextAfter, hasNext);
    }

    public long peerForMember(long conversationId, long userId) {
        assertMember(conversationId, userId);
        return conversations.peer(conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation unavailable"));
    }

    public List<Long> presencePeers(long userId) {
        return conversations.presencePeers(userId);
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
