package com.pintarapps.springforge.auth.model.result;

import com.pintarapps.springforge.auth.model.response.AuthResponse;

public record LoginResult(
        AuthResponse response,
        String refreshToken
) {
}
