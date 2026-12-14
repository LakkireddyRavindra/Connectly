package com.connectly.message.service;

import com.connectly.block.service.BlockService;
import com.connectly.common.exception.RequestFailure;
import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.conversation.service.ConversationService;
import com.connectly.message.dto.ChatDtos.Send;
import com.connectly.message.dto.ChatDtos.Text;
import com.connectly.message.repository.MessageRepository;
import com.connectly.user.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.*;

@Service
public class MessageService {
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

    @Transactional
    public Text send(long sender, Send input) {
        if (!limiter.allow(sender)) {
            throw new RequestFailure(TOO_MANY_REQUESTS, "Send limit reached.");
        }
        long recipient = conversations.peerForMember(input.conversationId(), sender);
        users.lockPair(sender, recipient);
        if (blocks.isBlockedEitherWay(sender, recipient)) {
            throw new RequestFailure(FORBIDDEN, "Messaging unavailable.");
        }
        var inserted = messages.insert(sender, input);
        var saved = inserted.orElseGet(() -> messages.existing(sender, input));
        if (inserted.isPresent()) {
            messages.addReceipt(saved.id(), recipient);
        }
        events.publishEvent(new Saved(saved, recipient, inserted.isPresent()));
        return saved;
    }

    @Transactional
    public void delivered(long recipient, long messageId) {
        long conversation = messages.receiptConversation(messageId, recipient)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt unavailable"));
        conversations.assertMember(conversation, recipient);
        messages.markDelivered(messageId, recipient);
    }
}
