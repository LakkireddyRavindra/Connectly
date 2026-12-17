package com.connectly.message.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;

public final class ChatDtos {
    private ChatDtos() {}

    public record Send(@Positive long conversationId, @NotBlank @Size(max = 128) String clientMessageId,
                       @NotBlank @Size(max = 4000) String content) {}

    public record Delivered(@Positive long messageId) {}

    public record Read(@Positive long conversationId,
                       @Positive @com.fasterxml.jackson.annotation.JsonAlias("messageId") long upToMessageId) {}

    public record Receipt(long conversationId, long messageId, long userId, String status) {}

    public record Typing(@Positive long conversationId, @NotNull Boolean typing) {}

    public record TypingIndicator(long conversationId, long userId, boolean typing, int expiresInMs) {}

    public record Text(long id, long conversationId, long senderId, String clientMessageId,
                       String content, Instant createdAt, Instant expiresAt) {}

    public record Ack(long conversationId, String clientMessageId, long messageId, String status, Instant createdAt, Instant expiresAt) {}

    public record Failure(int status, String message) {}
}
