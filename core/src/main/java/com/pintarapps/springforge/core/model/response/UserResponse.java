package com.pintarapps.springforge.core.model.response;

import java.util.List;

public record UserResponse(
        String id,
        String username,
        String email,
        List<String> roles
) {
}
