package com.pintarapps.springforge.auth.model.response;

import com.pintarapps.springforge.auth.model.UserRole;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String username,
        String email,
        UserRole role,
        boolean enabled,
        Instant createdAt
) {
}
