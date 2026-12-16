package com.connectly.chatrequest.service;

import com.connectly.block.service.BlockService;
import com.connectly.chatrequest.dto.ChatRequestView;
import com.connectly.chatrequest.dto.ChatRequestView.Status;
import com.connectly.chatrequest.repository.ChatRequestRepository;
import com.connectly.common.exception.RequestFailure;
import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.conversation.service.ConversationService;
import com.connectly.user.service.UserService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.http.HttpStatus.*;

@Service
public class ChatRequestService {
    private final ChatRequestRepository requests;
    private final UserService users;
    private final BlockService blocks;
    private final ConversationService conversations;
    private final Duration cooldown;

    public ChatRequestService(ChatRequestRepository requests, UserService users, BlockService blocks,
                              ConversationService conversations,
                              @Value("${connectly.chat.rejection-cooldown}") Duration cooldown) {
        if (cooldown.isNegative()) {
            throw new IllegalArgumentException("Rejection cooldown must be nonnegative");
        }
        this.requests = requests;
        this.users = users;
        this.blocks = blocks;
        this.conversations = conversations;
        this.cooldown = cooldown;
    }

    @Transactional
    public ChatRequestView send(long sender, long receiver) {
        if (sender == receiver) {
            throw new RequestFailure(BAD_REQUEST, "You cannot send a chat request to yourself.");
        }
        users.lockPair(sender, receiver);
        requireUnblocked(sender, receiver);
        if (conversations.existsBetween(sender, receiver)) {
            throw new RequestFailure(CONFLICT, "A conversation already exists.");
        }
        requests.pendingSender(sender, receiver).ifPresent(owner -> {
            throw new RequestFailure(CONFLICT, owner == sender
                    ? "You already have a pending request to this user."
                    : "This user already sent you a request. Accept or reject it in received requests.");
        });
        if (requests.lastRejection(sender, receiver)
                .filter(time -> time.plus(cooldown).isAfter(Instant.now())).isPresent()) {
            throw new RequestFailure(CONFLICT, "The rejection cooldown is still active.");
        }
        try {
            return requests.insert(sender, receiver);
        } catch (DuplicateKeyException ex) {
            throw new RequestFailure(CONFLICT, "A request between these users is already pending.");
        }
    }

    public List<ChatRequestView> received(long caller) {
        return requests.received(caller);
    }

    public List<ChatRequestView> sent(long caller) {
        return requests.sent(caller).stream()
                .map(item -> item.status() == Status.REJECTED
                        ? item.withRetryAt(item.updatedAt().plus(cooldown)) : item)
                .toList();
    }

    @Transactional
    public ChatRequestView accept(long caller, long id) {
        var accepted = transition(caller, id, Status.ACCEPTED);
        try {
            conversations.createDirect(accepted.senderId(), accepted.receiverId());
        } catch (DuplicateKeyException ex) {
            throw new RequestFailure(CONFLICT, "A conversation already exists.");
        }
        return accepted;
    }

    @Transactional
    public ChatRequestView reject(long caller, long id) {
        return transition(caller, id, Status.REJECTED);
    }

    @Transactional
    public ChatRequestView cancel(long caller, long id) {
        return transition(caller, id, Status.CANCELLED);
    }

    private ChatRequestView transition(long caller, long id, Status next) {
        var request = requests.find(id).orElseThrow(() -> new ResourceNotFoundException("Request unavailable"));
        long owner = next == Status.CANCELLED ? request.senderId() : request.receiverId();
        if (caller != owner) {
            throw new RequestFailure(FORBIDDEN, "You cannot perform this action on this request.");
        }
        users.lockPair(request.senderId(), request.receiverId());
        if (next == Status.ACCEPTED) {
            requireUnblocked(request.senderId(), request.receiverId());
        }
        // A competing transition may have committed while this transaction waited.
        return requests.transition(id, next)
                .orElseThrow(() -> new RequestFailure(CONFLICT, "This request is no longer pending."));
    }

    private void requireUnblocked(long a, long b) {
        if (blocks.isBlockedEitherWay(a, b)) {
            throw new RequestFailure(FORBIDDEN, "Chat requests are unavailable between these users.");
        }
    }
}
