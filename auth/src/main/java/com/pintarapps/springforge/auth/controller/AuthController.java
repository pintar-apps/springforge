package com.pintarapps.springforge.auth.controller;

import com.pintarapps.springforge.auth.model.request.LoginRequest;
import com.pintarapps.springforge.auth.model.request.RegisterRequest;
import com.pintarapps.springforge.auth.model.response.AuthResponse;
import com.pintarapps.springforge.auth.model.response.UserResponse;
import com.pintarapps.springforge.auth.model.result.LoginResult;
import com.pintarapps.springforge.auth.service.LoginService;
import com.pintarapps.springforge.auth.service.RegisterService;
import jakarta.validation.Valid;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final RegisterService registerService;
    private final LoginService loginService;

    private final String refreshTokenCookieName;
    private final String refreshTokenCookieSameSite;
    private final boolean refreshTokenCookieSecure;
    private final long refreshTokenExpirationDays;

    public AuthController(
            RegisterService registerService,
            LoginService loginService,
            @Value("${security.refresh-token.cookie-name}") String refreshTokenCookieName,
            @Value("${security.refresh-token.cookie-same-site}") String refreshTokenCookieSameSite,
            @Value("${security.refresh-token.cookie-secure}") boolean refreshTokenCookieSecure,
            @Value("${security.refresh-token.expiration-days}") long refreshTokenExpirationDays
    ) {
        this.registerService = registerService;
        this.loginService = loginService;
        this.refreshTokenCookieName = refreshTokenCookieName;
        this.refreshTokenCookieSameSite = refreshTokenCookieSameSite;
        this.refreshTokenCookieSecure = refreshTokenCookieSecure;
        this.refreshTokenExpirationDays = refreshTokenExpirationDays;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(registerService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResult result = loginService.login(request);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, createRefreshTokenCookie(result.refreshToken()).toString()).body(result.response());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@CookieValue(name = "${security.refresh-token.cookie-name}", required = false) String refreshToken) {
        LoginResult result = loginService.refresh(refreshToken);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, createRefreshTokenCookie(result.refreshToken()).toString()).body(result.response());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = "${security.refresh-token.cookie-name}", required = false) String refreshToken) {
        loginService.logout(refreshToken);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clearRefreshTokenCookie().toString()).build();
    }

    @GetMapping("/csrf")
    public CsrfToken csrf(CsrfToken csrfToken) {
        return csrfToken;
    }

    private @NonNull ResponseCookie createRefreshTokenCookie(String refreshToken) {
        return ResponseCookie
                .from(refreshTokenCookieName, refreshToken)
                .httpOnly(true)
                .secure(refreshTokenCookieSecure)
                .sameSite(refreshTokenCookieSameSite)
                .path("/api/v1/auth")
                .maxAge(Duration.ofDays(refreshTokenExpirationDays))
                .build();
    }

    private @NonNull ResponseCookie clearRefreshTokenCookie() {
        return ResponseCookie
                .from(refreshTokenCookieName, "")
                .httpOnly(true)
                .secure(refreshTokenCookieSecure)
                .sameSite(refreshTokenCookieSameSite)
                .path("/api/v1/auth")
                .maxAge(Duration.ZERO)
                .build();
    }
}
