package com.connectly.conversation.dto;

import java.time.Instant;

public record ConversationView(long id, String conversationType, Instant createdAt, Peer peer,
                               Preview lastMessage, long unreadCount, boolean blockedByMe, boolean blockedMe, long historyVersion, int disappearingSeconds) {
    public record Peer(long id, String username, String displayName, String profileImage, String nickname) {}

    public record Preview(long id, long senderId, String messageType, String preview, Instant createdAt) {}
}
