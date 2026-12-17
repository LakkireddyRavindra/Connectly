package com.connectly.conversation.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ChatChanges {
    public record Change(long user, long conversationId) {}
    private final ApplicationEventPublisher events;
    private final ObjectProvider<SimpMessagingTemplate> broker;

    public ChatChanges(ApplicationEventPublisher events, ObjectProvider<SimpMessagingTemplate> broker) {
        this.events = events;
        this.broker = broker;
    }

    public void refresh(long conversationId, long... users) {
        for (long user : users) events.publishEvent(new Change(user, conversationId));
    }

    @TransactionalEventListener
    public void committed(Change change) {
        broker.getObject().convertAndSendToUser(Long.toString(change.user()), "/queue/changes", change);
    }
}
