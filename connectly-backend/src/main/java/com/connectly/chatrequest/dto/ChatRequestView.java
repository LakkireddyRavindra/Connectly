package com.connectly.chatrequest.dto;

import java.time.Instant;

public record ChatRequestView(long id, long senderId, long receiverId, Status status,
                              Instant createdAt, Instant updatedAt, Instant retryAt) {
    public ChatRequestView(long id, long senderId, long receiverId, Status status,
                           Instant createdAt, Instant updatedAt) {
        this(id, senderId, receiverId, status, createdAt, updatedAt, null);
    }

    public ChatRequestView withRetryAt(Instant deadline) {
        return new ChatRequestView(id, senderId, receiverId, status, createdAt, updatedAt, deadline);
    }

    public enum Status { PENDING, ACCEPTED, REJECTED, CANCELLED }
}
