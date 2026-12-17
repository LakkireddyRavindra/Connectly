package com.connectly.conversation.dto;

import java.time.Instant;

public record MessageView(long id, long conversationId, long senderId, String messageType,
                          String content, Instant createdAt, Instant updatedAt, Long mediaId, Instant editedAt, Instant deletedAt, Instant expiresAt, String status) {}
