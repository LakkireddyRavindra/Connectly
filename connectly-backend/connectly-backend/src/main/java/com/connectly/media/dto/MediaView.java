package com.connectly.media.dto;

public record MediaView(long id, long messageId, long conversationId, String contentType, long size) {}
