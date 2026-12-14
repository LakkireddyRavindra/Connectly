package com.connectly.chatrequest.dto;

import jakarta.validation.constraints.Positive;

public record SendRequest(@Positive long receiverId) {}
