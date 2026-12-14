package com.connectly.message.config;

import com.connectly.conversation.service.ConversationService;
import java.security.Principal;
import java.time.Instant;
import java.util.regex.Pattern;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.*;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Component
public class StompAuthorization implements ChannelInterceptor {
    private static final java.util.Set<String> SENDS = java.util.Set.of(
            "/app/chat.send", "/app/chat.delivered", "/app/chat.read", "/app/chat.typing");
    private static final Pattern TOPIC = Pattern.compile("/topic/conversations/([1-9][0-9]{0,18})");
    private static final Pattern PRIVATE = Pattern.compile("/user/queue/[a-zA-Z0-9_-]+");
    private final JwtDecoder decoder;
    private final ConversationService conversations;
    private final SocketSessions sessions;

    public StompAuthorization(JwtDecoder decoder, ConversationService conversations, SocketSessions sessions) {
        this.decoder = decoder;
        this.conversations = conversations;
        this.sessions = sessions;
    }

    private record Identity(long id, Instant expires) implements Principal {
        public String getName() {
            return Long.toString(id);
        }
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        var headers = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (headers == null) {
            throw denied();
        }
        StompCommand command = headers.getCommand();
        if (command == null || command == StompCommand.DISCONNECT) {
            return message;
        }
        if (command == StompCommand.CONNECT || command == StompCommand.STOMP) {
            String auth = headers.getFirstNativeHeader("Authorization");
            headers.removeNativeHeader("Authorization");
            if (headers.getUser() != null || auth == null || !auth.startsWith("Bearer ")) {
                throw denied();
            }
            var jwt = decoder.decode(auth.substring(7));
            var user = new Identity(Long.parseLong(jwt.getSubject()), jwt.getExpiresAt());
            if (user.expires() == null || !Instant.now().isBefore(user.expires())) {
                throw denied();
            }
            var session = (WebSocketSession) headers.getSessionAttributes().get(SocketSessions.SESSION);
            sessions.expireAt(session, user.expires());
            headers.setUser(user);
            return message;
        }
        if (!(headers.getUser() instanceof Identity user) || !Instant.now().isBefore(user.expires())) {
            throw denied();
        }
        String destination = headers.getDestination();
        switch (command) {
            case SUBSCRIBE -> {
                if (destination == null) {
                    throw denied();
                }
                var topic = TOPIC.matcher(destination);
                if (topic.matches()) {
                    conversations.assertMember(Long.parseLong(topic.group(1)), user.id());
                } else if (!PRIVATE.matcher(destination).matches()) {
                    throw denied();
                }
            }
            case SEND -> {
                if (destination == null || !SENDS.contains(destination)) {
                    throw denied();
                }
            }
            case UNSUBSCRIBE -> { }
            default -> throw denied();
        }
        return message;
    }

    private static SecurityException denied() {
        return new SecurityException("STOMP frame rejected");
    }
}
