package com.connectly.media.service;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class MediaPublisher {
    public record Notification(long id, long conversationId, long senderId, String messageType,
                               long mediaId, String contentType, java.time.Instant createdAt, java.time.Instant expiresAt) {}

    private final SimpMessagingTemplate broker;

    public MediaPublisher(SimpMessagingTemplate broker) {
        this.broker = broker;
    }

    @TransactionalEventListener
    public void afterCommit(MediaService.Posted event) {
        var media = event.media();
        String type = media.contentType().startsWith("video/") ? "VIDEO" : "IMAGE";
        broker.convertAndSendToUser(Long.toString(event.recipient()), "/queue/messages",
                new Notification(media.messageId(), media.conversationId(), event.sender(), type,
                        media.id(), media.contentType(), media.createdAt(), media.expiresAt()));
    }
}
