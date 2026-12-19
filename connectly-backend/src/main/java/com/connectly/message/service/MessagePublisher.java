package com.connectly.message.service;

import com.connectly.message.dto.ChatDtos.Ack;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class MessagePublisher {
    private final SimpMessagingTemplate broker;

    public MessagePublisher(SimpMessagingTemplate broker) {
        this.broker = broker;
    }

    @EventListener
    public void typing(MessageService.TypingChanged event) {
        broker.convertAndSendToUser(Long.toString(event.peer()), "/queue/typing", event.indicator());
    }

    @TransactionalEventListener
    public void receipt(MessageService.ReceiptChanged event) {
        broker.convertAndSendToUser(Long.toString(event.sender()), "/queue/receipts", event.receipt());
    }

    @TransactionalEventListener
    public void afterCommit(MessageService.Saved event) {
        var message = event.message();
        if (event.firstSend()) {
            broker.convertAndSendToUser(Long.toString(event.recipient()), "/queue/messages", message);
        }
        broker.convertAndSendToUser(Long.toString(message.senderId()), "/queue/acks",
                new Ack(message.conversationId(), message.clientMessageId(), message.id(), "SENT", message.createdAt(), message.expiresAt()));
    }
}
