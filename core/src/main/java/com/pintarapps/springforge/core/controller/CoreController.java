package com.pintarapps.springforge.core.controller;

import com.pintarapps.springforge.core.model.response.UserResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/core")
public class CoreController {

    @GetMapping("/me")
    public UserResponse getCurrentUser(@AuthenticationPrincipal @NonNull Jwt jwt) {
        return new UserResponse(
                jwt.getSubject(),
                jwt.getClaimAsString("username"),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsStringList("roles")
        );
    }
}
