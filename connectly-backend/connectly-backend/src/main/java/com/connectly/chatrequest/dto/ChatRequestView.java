package com.connectly.chatrequest.dto;

import java.time.Instant;

public record ChatRequestView(long id, long senderId, long receiverId, Status status,
                              Instant createdAt, Instant updatedAt) {
    public enum Status { PENDING, ACCEPTED, REJECTED, CANCELLED }
}
