package com.connectly.message.config;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecoratorFactory;

@Component
public class SocketSessions implements WebSocketHandlerDecoratorFactory {
    static final String SESSION = SocketSessions.class.getName();
    private static final String TIMER = SESSION + ".expiry";
    private final ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1);

    public SocketSessions() {
        scheduler.setRemoveOnCancelPolicy(true);
    }

    @Override
    public WebSocketHandler decorate(WebSocketHandler handler) {
        return new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                session.getAttributes().put(SESSION, session);
                super.afterConnectionEstablished(session);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
                if (session.getAttributes().remove(TIMER) instanceof ScheduledFuture<?> task) {
                    task.cancel(false);
                }
                session.getAttributes().remove(SESSION);
                super.afterConnectionClosed(session, status);
            }
        };
    }

    void expireAt(WebSocketSession session, Instant expiry) {
        long delay = Duration.between(Instant.now(), expiry).toMillis();
        var task = scheduler.schedule(() -> {
            try {
                session.close(CloseStatus.POLICY_VIOLATION);
            } catch (IOException ignored) {
                // Transport already closed.
            }
        }, delay, TimeUnit.MILLISECONDS);
        session.getAttributes().put(TIMER, task);
        if (!session.isOpen()) {
            task.cancel(false);
        }
    }

    @PreDestroy
    void shutdown() {
        scheduler.shutdownNow();
    }
}
