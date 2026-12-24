package com.pintarapps.springforge.auth.service;

import com.pintarapps.springforge.auth.entity.RefreshToken;
import com.pintarapps.springforge.auth.entity.Role;
import com.pintarapps.springforge.auth.entity.User;
import com.pintarapps.springforge.auth.model.request.LoginRequest;
import com.pintarapps.springforge.auth.model.result.LoginResult;
import com.pintarapps.springforge.auth.repository.RefreshTokenRepository;
import com.pintarapps.springforge.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoginServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private LoginService loginService;
    private User user;
    private LoginRequest request;

    @BeforeEach
    void setUp() {
        loginService = new LoginService(userRepository, refreshTokenRepository, passwordEncoder, jwtService, 7L);
        user = new User("testuser", "test@example.com", "encoded-password", new Role("USER"));
        user.setId(UUID.randomUUID());
        request = new LoginRequest("testuser", "StrongPassword123!");
    }

    @Test
    @DisplayName("Authenticates user with valid credentials")
    void login_shouldAuthenticateUserSuccessfully() {
        when(userRepository.findByUsernameOrEmail("testuser", "testuser")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.password(), user.getPassword())).thenReturn(true);
        when(jwtService.generateAccessToken(user)).thenReturn("access-token");
        when(jwtService.getAccessTokenExpiration()).thenReturn(600L);

        LoginResult result = loginService.login(request);

        assertThat(result).isNotNull();
        assertThat(result.response().accessToken()).isEqualTo("access-token");
        assertThat(result.response().tokenType()).isEqualTo("Bearer");
        assertThat(result.refreshToken()).isNotBlank();

        verify(refreshTokenRepository).save(any(RefreshToken.class));
        verify(jwtService).generateAccessToken(user);
    }

    @Test
    @DisplayName("Rejects login when user does not exist")
    void login_shouldRejectUnknownUser() {
        when(userRepository.findByUsernameOrEmail("testuser", "testuser")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> loginService.login(request)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Rejects login with incorrect password")
    void login_shouldRejectIncorrectPassword() {
        when(userRepository.findByUsernameOrEmail("testuser", "testuser")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.password(), user.getPassword())).thenReturn(false);

        assertThatThrownBy(() -> loginService.login(request)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");

        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Rejects login when user is disabled")
    void login_shouldRejectDisabledUser() {
        user.setEnabled(false);

        when(userRepository.findByUsernameOrEmail("testuser", "testuser")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.password(), user.getPassword())).thenReturn(true);

        assertThatThrownBy(() -> loginService.login(request)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");

        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Rejects password exceeding 72 bytes")
    void login_shouldRejectPasswordExceeding72Bytes() {
        LoginRequest invalidRequest = new LoginRequest("testuser", "a".repeat(73));

        assertThatThrownBy(() -> loginService.login(invalidRequest)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("400 BAD_REQUEST");

        verify(userRepository, never()).findByUsernameOrEmail(anyString(), anyString());
    }

    @Test
    @DisplayName("Refreshes token and revokes previous token")
    void refresh_shouldRotateRefreshToken() {
        String rawToken = "existing-refresh-token";
        String tokenHash = hash(rawToken);

        RefreshToken currentToken = new RefreshToken(user, tokenHash, UUID.randomUUID(), Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(currentToken));
        when(jwtService.generateAccessToken(user)).thenReturn("new-access-token");
        when(jwtService.getAccessTokenExpiration()).thenReturn(600L);

        LoginResult result = loginService.refresh(rawToken);

        assertThat(result).isNotNull();
        assertThat(result.response().accessToken()).isEqualTo("new-access-token");
        assertThat(result.refreshToken()).isNotBlank();
        assertThat(result.refreshToken()).isNotEqualTo(rawToken);
        assertThat(currentToken.isRevoked()).isTrue();

        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Rejects expired refresh token")
    void refresh_shouldRejectExpiredToken() {
        String rawToken = "expired-refresh-token";
        String tokenHash = hash(rawToken);

        RefreshToken expiredToken = new RefreshToken(user, tokenHash, UUID.randomUUID(), Instant.now().minusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(expiredToken));

        assertThatThrownBy(() -> loginService.refresh(rawToken)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");

        assertThat(expiredToken.isRevoked()).isTrue();
        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Rejects reuse of revoked refresh token and revokes token family")
    void refresh_shouldRevokeTokenFamilyWhenTokenIsReused() {
        String rawToken = "reused-refresh-token";
        UUID familyId = UUID.randomUUID();

        RefreshToken revokedToken = new RefreshToken(user, hash(rawToken), familyId, Instant.now().plusSeconds(3600));

        revokedToken.revoke();

        RefreshToken anotherToken = new RefreshToken(user, "another-hash", familyId, Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(hash(rawToken))).thenReturn(Optional.of(revokedToken));
        when(refreshTokenRepository.findAllByFamilyId(familyId)).thenReturn(List.of(revokedToken, anotherToken));

        assertThatThrownBy(() -> loginService.refresh(rawToken)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");
        assertThat(anotherToken.isRevoked()).isTrue();

        verify(refreshTokenRepository).findAllByFamilyId(familyId);
        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Rejects refresh when token does not exist")
    void refresh_shouldRejectUnknownToken() {
        String rawToken = "unknown-refresh-token";

        when(refreshTokenRepository.findByTokenHash(hash(rawToken))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> loginService.refresh(rawToken)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");
    }

    @Test
    @DisplayName("Rejects refresh when user is disabled")
    void refresh_shouldRejectDisabledUser() {
        user.setEnabled(false);

        UUID familyId = UUID.randomUUID();

        RefreshToken token = new RefreshToken(user, hash("valid-refresh-token"), familyId, Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(hash("valid-refresh-token"))).thenReturn(Optional.of(token));
        when(refreshTokenRepository.findAllByFamilyId(familyId)).thenReturn(List.of(token));

        assertThatThrownBy(() -> loginService.refresh("valid-refresh-token")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");
        assertThat(token.isRevoked()).isTrue();

        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Revokes refresh token during logout")
    void logout_shouldRevokeRefreshToken() {
        String rawToken = "logout-refresh-token";

        RefreshToken token = new RefreshToken(user, hash(rawToken), UUID.randomUUID(), Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(hash(rawToken))).thenReturn(Optional.of(token));

        loginService.logout(rawToken);

        assertThat(token.isRevoked()).isTrue();
    }

    @Test
    @DisplayName("Ignores logout when refresh token is missing")
    void logout_shouldIgnoreMissingToken() {
        loginService.logout(null);

        verifyNoInteractions(refreshTokenRepository);
    }

    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
