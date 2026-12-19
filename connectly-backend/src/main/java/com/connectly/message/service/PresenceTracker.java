package com.connectly.message.service;

import com.connectly.conversation.service.ConversationService;
import com.connectly.message.dto.Presence;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

@Component
public class PresenceTracker {
    private static final Logger log = LoggerFactory.getLogger(PresenceTracker.class);
    private static final String QUEUE = "/queue/presence";

    // Only the scheduler thread touches this map, including delayed offline transitions.
    private final Map<Long, ConnectionState> online = new HashMap<>();
    private final ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1);
    private final ConversationService conversations;
    private final SimpMessagingTemplate broker;
    private final Duration grace;

    private static final class ConnectionState {
        final Set<String> sessions = new HashSet<>();
        ScheduledFuture<?> pendingOffline;
    }

    public PresenceTracker(ConversationService conversations, SimpMessagingTemplate broker,
                           @Value("${connectly.chat.presence-grace}") Duration grace) {
        if (grace.isNegative()) {
            throw new IllegalArgumentException("Presence grace must be nonnegative");
        }
        this.conversations = conversations;
        this.broker = broker;
        this.grace = grace;
        scheduler.setRemoveOnCancelPolicy(true);
    }

    @EventListener
    public void connected(SessionConnectedEvent event) {
        if (event.getUser() == null) {
            return;
        }
        long user = Long.parseLong(event.getUser().getName());
        String session = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        scheduler.execute(() -> {
            boolean newlyOnline = !online.containsKey(user);
            var state = online.computeIfAbsent(user, ignored -> new ConnectionState());
            state.sessions.add(session);
            if (state.pendingOffline != null) {
                state.pendingOffline.cancel(false);
                state.pendingOffline = null;
            }
            if (newlyOnline) {
                announce(user, true);
            }
        });
    }

    @EventListener
    public void disconnected(SessionDisconnectEvent event) {
        if (event.getUser() == null) {
            return;
        }
        long user = Long.parseLong(event.getUser().getName());
        String session = event.getSessionId();
        scheduler.execute(() -> {
            var state = online.get(user);
            if (state == null || !state.sessions.remove(session) || !state.sessions.isEmpty()) {
                return;
            }
            state.pendingOffline = scheduler.schedule(() -> {
                if (state.sessions.isEmpty() && online.remove(user, state)) {
                    announce(user, false);
                }
            }, grace.toMillis(), TimeUnit.MILLISECONDS);
        });
    }

    @EventListener
    public void subscribed(SessionSubscribeEvent event) {
        var headers = event.getMessage().getHeaders();
        if (event.getUser() == null || !("/user" + QUEUE).equals(SimpMessageHeaderAccessor.getDestination(headers))) {
            return;
        }
        long user = Long.parseLong(event.getUser().getName());
        String session = SimpMessageHeaderAccessor.getSessionId(headers);
        scheduler.execute(() -> {
            for (long peer : eligiblePeers(user)) {
                if (online.containsKey(peer)) {
                    var target = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
                    target.setSessionId(session);
                    target.setLeaveMutable(true);
                    broker.convertAndSendToUser(Long.toString(user), QUEUE, new Presence(peer, true),
                            target.getMessageHeaders());
                }
            }
        });
    }

    private void announce(long user, boolean active) {
        for (long peer : eligiblePeers(user)) {
            if (online.containsKey(peer)) {
                broker.convertAndSendToUser(Long.toString(peer), QUEUE, new Presence(user, active));
            }
        }
    }

    private java.util.List<Long> eligiblePeers(long user) {
        try {
            return conversations.presencePeers(user);
        } catch (RuntimeException ex) {
            log.warn("Presence lookup failed: {}", ex.getClass().getSimpleName());
            return java.util.List.of();
        }
    }

    @PreDestroy
    void shutdown() {
        scheduler.shutdownNow();
    }
}
