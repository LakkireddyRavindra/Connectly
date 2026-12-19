package com.connectly.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ProfileUpdate(@NotBlank @Size(max = 100) String displayName,
                            @Pattern(regexp = "[a-z0-9_]{3,30}") String username,
                            @Size(max = 65536) String profileImage,
                            @Size(max = 500) String bio) {}
