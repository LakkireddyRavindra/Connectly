package com.connectly.auth.dto;

import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;

public final class AuthDtos {
    private AuthDtos() {}

    public record Register(@NotNull @Pattern(regexp = "[a-z0-9_]{3,30}") String username,
                           @NotBlank @Email @Size(max = 254) String email,
                           @NotBlank @Size(min = 8, max = 72) String password,
                           @Size(max = 100) String displayName) {
        @AssertTrue
        public boolean isWithinBcryptLimit() {
            return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }

    public record Login(@NotBlank @Size(max = 30) String username,
                        @NotBlank @Size(max = 72) String password) {
        @AssertTrue
        public boolean isWithinBcryptLimit() {
            return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }

    public record Refresh(@NotBlank @Size(max = 128) String refreshToken) {}

    public record Tokens(String accessToken, String refreshToken, String tokenType, long expiresIn) {}
}
