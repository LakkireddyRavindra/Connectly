package com.connectly.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProfileUpdate(@NotBlank @Size(max = 100) String displayName,
                            @Size(max = 2048) String profileImage,
                            @Size(max = 500) String bio) {}
