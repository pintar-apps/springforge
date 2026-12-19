package com.pintarapps.springforge.auth.model.response;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String username,
        String email,
        Set<String> roles,
        boolean enabled,
        Instant createdAt
) {
}
