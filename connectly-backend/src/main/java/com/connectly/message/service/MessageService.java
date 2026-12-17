package com.connectly.message.service;

import com.connectly.block.service.BlockService;
import com.connectly.common.exception.RequestFailure;
import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.conversation.service.ConversationService;
import com.connectly.message.dto.ChatDtos.Send;
import com.connectly.message.dto.ChatDtos.Receipt;
import com.connectly.message.dto.ChatDtos.TypingIndicator;
import com.connectly.message.dto.ChatDtos.Text;
import com.connectly.message.repository.MessageRepository;
import com.connectly.user.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.*;

@Service
public class MessageService {
    public record ReceiptChanged(long sender, Receipt receipt) {}
    public record TypingChanged(long peer, TypingIndicator indicator) {}

    public record MediaMessage(long id, long recipient, java.time.Instant createdAt, java.time.Instant expiresAt) {}

    public record Saved(Text message, long recipient, boolean firstSend) {}

    private final MessageRepository messages;
    private final ConversationService conversations;
    private final UserService users;
    private final BlockService blocks;
    private final SendRateLimiter limiter;
    private final ApplicationEventPublisher events;

    public MessageService(MessageRepository messages, ConversationService conversations, UserService users,
                          BlockService blocks, SendRateLimiter limiter, ApplicationEventPublisher events) {
        this.messages = messages;
        this.conversations = conversations;
        this.users = users;
        this.blocks = blocks;
        this.limiter = limiter;
        this.events = events;
    }

    private long authorizeSend(long sender, long conversationId) {
        if (!limiter.allow(sender)) {
            throw new RequestFailure(TOO_MANY_REQUESTS, "Send limit reached.");
        }
        long recipient = conversations.peerForMember(conversationId, sender);
        users.lockPair(sender, recipient);
        if (blocks.isBlockedEitherWay(sender, recipient)) {
            throw new RequestFailure(FORBIDDEN, "Messaging unavailable.");
        }
        return recipient;
    }

    @Transactional
    public Text send(long sender, Send input) {
        long recipient = authorizeSend(sender, input.conversationId());
        var inserted = messages.insert(sender, input);
        var saved = inserted.orElseGet(() -> messages.existing(sender, input));
        if (inserted.isPresent()) {
            messages.addReceipt(saved.id(), recipient);
        }
        events.publishEvent(new Saved(saved, recipient, inserted.isPresent()));
        return saved;
    }

    @Transactional
    public MediaMessage createMedia(long sender, long conversationId, boolean video) {
        long peer = authorizeSend(sender, conversationId);
        var media = messages.insertMedia(conversationId, sender, video ? "VIDEO" : "IMAGE",
                java.util.UUID.randomUUID().toString());
        messages.addReceipt(media.id(), peer);
        return new MediaMessage(media.id(), peer, media.createdAt(), media.expiresAt());
    }

    @Transactional
    public void delivered(long recipient, long messageId) {
        long conversation = messages.receiptConversation(messageId, recipient)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt unavailable"));
        long peer = conversations.peerForMember(conversation, recipient);
        if (messages.markDelivered(messageId, recipient)) {
            notifyReceipt(peer, new Receipt(conversation, messageId, recipient, "DELIVERED"));
        }
    }

    @Transactional
    public void read(long recipient, long conversation, long upTo) {
        long peer = conversations.peerForMember(conversation, recipient);
        if (!messages.contains(conversation, upTo)) {
            throw new ResourceNotFoundException("Message unavailable");
        }
        if (messages.readThrough(conversation, recipient, upTo) > 0) {
            notifyReceipt(peer, new Receipt(conversation, upTo, recipient, "READ"));
        }
    }

    private void notifyReceipt(long peer, Receipt receipt) {
        if (!blocks.isBlockedEitherWay(peer, receipt.userId())) {
            events.publishEvent(new ReceiptChanged(peer, receipt));
        }
    }

    public void typing(long user, long conversation, boolean active) {
        long peer = conversations.peerForMember(conversation, user);
        if (blocks.isBlockedEitherWay(user, peer)) {
            throw new RequestFailure(FORBIDDEN, "Messaging unavailable.");
        }
        events.publishEvent(new TypingChanged(peer,
                new TypingIndicator(conversation, user, active, active ? 5000 : 0)));
    }
}
