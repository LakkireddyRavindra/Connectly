package com.connectly.user.dto;

public record UserProfile(long id, String username, String email, String displayName,
                          String profileImage, String bio) {}
