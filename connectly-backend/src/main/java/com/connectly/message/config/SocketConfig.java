package com.connectly.message.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.config.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

@Configuration(proxyBeanMethods = false)
@EnableWebSocketMessageBroker
public class SocketConfig implements WebSocketMessageBrokerConfigurer {
    private final StompAuthorization authorization;
    private final SocketSessions sessions;

    public SocketConfig(StompAuthorization authorization, SocketSessions sessions) {
        this.authorization = authorization;
        this.sessions = sessions;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        var endpoint = registry.addEndpoint("/ws");
        String origin = System.getenv("FRONTEND_ORIGIN");
        if (origin != null && !origin.isBlank()) {
            endpoint.setAllowedOrigins(origin);
        }

        registry.setErrorHandler(new StompSubProtocolErrorHandler() {
            @Override
            public Message<byte[]> handleClientMessageProcessingError(Message<byte[]> client, Throwable ex) {
                var error = StompHeaderAccessor.create(StompCommand.ERROR);
                error.setMessage("STOMP frame rejected");
                return MessageBuilder.createMessage(new byte[0], error.getMessageHeaders());
            }
        });
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry broker) {
        broker.enableSimpleBroker("/queue", "/topic");
        broker.setApplicationDestinationPrefixes("/app");
        broker.setUserDestinationPrefix("/user");
        broker.setPreservePublishOrder(true);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        // Process frames in socket order and propagate interceptor failures to the STOMP error handler.
        registration.executor(new org.springframework.core.task.SyncTaskExecutor()).interceptors(authorization);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration transport) {
        transport.addDecoratorFactory(sessions).setMessageSizeLimit(32 * 1024)
                .setSendBufferSizeLimit(256 * 1024).setSendTimeLimit(10000).setTimeToFirstMessage(10000);
    }
}
