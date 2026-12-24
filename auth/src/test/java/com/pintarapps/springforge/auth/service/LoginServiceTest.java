package com.pintarapps.springforge.auth.service;

import com.pintarapps.springforge.auth.entity.RefreshToken;
import com.pintarapps.springforge.auth.entity.Role;
import com.pintarapps.springforge.auth.entity.User;
import com.pintarapps.springforge.auth.model.request.LoginRequest;
import com.pintarapps.springforge.auth.model.result.LoginResult;
import com.pintarapps.springforge.auth.repository.RefreshTokenRepository;
import com.pintarapps.springforge.auth.repository.UserRepository;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoginServiceTest {

    private static final long REFRESH_EXPIRATION_DAYS = 7;
    private static final long ABSOLUTE_EXPIRATION_DAYS = 30;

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
        loginService = new LoginService(userRepository, refreshTokenRepository, passwordEncoder, jwtService);

        ReflectionTestUtils.setField(loginService, "refreshTokenExpirationDays", REFRESH_EXPIRATION_DAYS);
        ReflectionTestUtils.setField(loginService, "absoluteExpirationDays", ABSOLUTE_EXPIRATION_DAYS);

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

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);

        verify(refreshTokenRepository).save(captor.capture());

        RefreshToken savedToken = captor.getValue();

        assertThat(savedToken.getExpiresAt()).isNotNull();
        assertThat(savedToken.getAbsoluteExpiresAt()).isNotNull();
        assertThat(savedToken.getAbsoluteExpiresAt()).isAfter(savedToken.getExpiresAt());
        assertThat(Duration.between(savedToken.getExpiresAt(), savedToken.getAbsoluteExpiresAt())).isEqualTo(Duration.ofDays(23));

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

        UUID familyId = UUID.randomUUID();

        Instant absoluteExpiresAt = Instant.now().plus(Duration.ofDays(ABSOLUTE_EXPIRATION_DAYS));

        RefreshToken currentToken = createRefreshToken(
                tokenHash,
                familyId,
                Instant.now().plus(Duration.ofDays(REFRESH_EXPIRATION_DAYS)),
                absoluteExpiresAt
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(currentToken));
        when(jwtService.generateAccessToken(user)).thenReturn("new-access-token");
        when(jwtService.getAccessTokenExpiration()).thenReturn(600L);

        LoginResult result = loginService.refresh(rawToken);

        assertThat(result).isNotNull();
        assertThat(result.response().accessToken()).isEqualTo("new-access-token");
        assertThat(result.refreshToken()).isNotBlank();
        assertThat(result.refreshToken()).isNotEqualTo(rawToken);
        assertThat(currentToken.isRevoked()).isTrue();

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);

        verify(refreshTokenRepository).save(captor.capture());

        RefreshToken newToken = captor.getValue();

        assertThat(newToken.getFamilyId()).isEqualTo(familyId);
        assertThat(newToken.getAbsoluteExpiresAt()).isEqualTo(absoluteExpiresAt);
        assertThat(newToken.isRevoked()).isFalse();
    }

    @Test
    @DisplayName("Rejects expired refresh token")
    void refresh_shouldRejectExpiredToken() {
        String rawToken = "expired-refresh-token";
        String tokenHash = hash(rawToken);

        RefreshToken expiredToken = createRefreshToken(
                tokenHash,
                UUID.randomUUID(),
                Instant.now().minusSeconds(3600),
                Instant.now().plus(Duration.ofDays(ABSOLUTE_EXPIRATION_DAYS))
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(expiredToken));

        assertThatThrownBy(() -> loginService.refresh(rawToken)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");
        assertThat(expiredToken.isRevoked()).isTrue();

        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Rejects refresh when absolute expiration has passed")
    void refresh_shouldRejectAbsoluteExpiredToken() {
        String rawToken = "absolute-expired-token";
        String tokenHash = hash(rawToken);

        UUID familyId = UUID.randomUUID();

        RefreshToken expiredToken = createRefreshToken(
                tokenHash,
                familyId,
                Instant.now().plus(Duration.ofDays(REFRESH_EXPIRATION_DAYS)),
                Instant.now().minusSeconds(3600)
        );

        RefreshToken anotherToken = createRefreshToken(
                "another-hash",
                familyId,
                Instant.now().plus(Duration.ofDays(REFRESH_EXPIRATION_DAYS)),
                Instant.now().minusSeconds(3600)
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(expiredToken));
        when(refreshTokenRepository.findAllByFamilyId(familyId)).thenReturn(List.of(expiredToken, anotherToken));

        assertThatThrownBy(() -> loginService.refresh(rawToken)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");
        assertThat(expiredToken.isRevoked()).isTrue();
        assertThat(anotherToken.isRevoked()).isTrue();

        verify(refreshTokenRepository).findAllByFamilyId(familyId);
        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Rejects reuse of revoked refresh token and revokes token family")
    void refresh_shouldRevokeTokenFamilyWhenTokenIsReused() {
        String rawToken = "reused-refresh-token";
        UUID familyId = UUID.randomUUID();

        RefreshToken revokedToken = createRefreshToken(
                hash(rawToken),
                familyId,
                Instant.now().plusSeconds(3600),
                Instant.now().plus(Duration.ofDays(ABSOLUTE_EXPIRATION_DAYS))
        );

        revokedToken.revoke();

        RefreshToken anotherToken = createRefreshToken(
                "another-hash",
                familyId,
                Instant.now().plusSeconds(3600),
                Instant.now().plus(Duration.ofDays(ABSOLUTE_EXPIRATION_DAYS))
        );

        when(refreshTokenRepository.findByTokenHash(hash(rawToken))).thenReturn(Optional.of(revokedToken));
        when(refreshTokenRepository.findAllByFamilyId(familyId)).thenReturn(List.of(revokedToken, anotherToken));

        assertThatThrownBy(() -> loginService.refresh(rawToken)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");
        assertThat(revokedToken.isRevoked()).isTrue();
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

        RefreshToken token = createRefreshToken(
                hash("valid-refresh-token"),
                familyId,
                Instant.now().plusSeconds(3600),
                Instant.now().plus(Duration.ofDays(ABSOLUTE_EXPIRATION_DAYS))
        );

        when(refreshTokenRepository.findByTokenHash(hash("valid-refresh-token"))).thenReturn(Optional.of(token));
        when(refreshTokenRepository.findAllByFamilyId(familyId)).thenReturn(List.of(token));

        assertThatThrownBy(() -> loginService.refresh("valid-refresh-token")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");
        assertThat(token.isRevoked()).isTrue();

        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("Revokes entire refresh token family during logout")
    void logout_shouldRevokeRefreshTokenFamily() {
        String rawToken = "logout-refresh-token";
        UUID familyId = UUID.randomUUID();

        RefreshToken token = createRefreshToken(
                hash(rawToken),
                familyId,
                Instant.now().plusSeconds(3600),
                Instant.now().plus(Duration.ofDays(ABSOLUTE_EXPIRATION_DAYS))
        );

        RefreshToken anotherToken = createRefreshToken(
                "another-hash",
                familyId,
                Instant.now().plusSeconds(3600),
                Instant.now().plus(Duration.ofDays(ABSOLUTE_EXPIRATION_DAYS))
        );

        when(refreshTokenRepository.findByTokenHash(hash(rawToken))).thenReturn(Optional.of(token));
        when(refreshTokenRepository.findAllByFamilyId(familyId)).thenReturn(List.of(token, anotherToken));

        loginService.logout(rawToken);

        assertThat(token.isRevoked()).isTrue();
        assertThat(anotherToken.isRevoked()).isTrue();

        verify(refreshTokenRepository).findAllByFamilyId(familyId);
    }

    @Test
    @DisplayName("Ignores logout when refresh token is missing")
    void logout_shouldIgnoreMissingToken() {
        loginService.logout(null);

        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    @DisplayName("Revokes entire token family when absolute expiration is reached")
    void refresh_shouldRevokeEntireFamilyWhenAbsoluteExpirationIsReached() {
        String rawToken = "absolute-expired-refresh-token";
        UUID familyId = UUID.randomUUID();

        Instant expiredAbsoluteExpiration = Instant.now().minusSeconds(3600);
        RefreshToken expiredToken = createRefreshToken(hash(rawToken), familyId, expiredAbsoluteExpiration, expiredAbsoluteExpiration);
        RefreshToken anotherToken = createRefreshToken("another-token-hash", familyId, expiredAbsoluteExpiration, expiredAbsoluteExpiration);

        when(refreshTokenRepository.findByTokenHash(hash(rawToken))).thenReturn(Optional.of(expiredToken));
        when(refreshTokenRepository.findAllByFamilyId(familyId)).thenReturn(List.of(expiredToken, anotherToken));

        assertThatThrownBy(() -> loginService.refresh(rawToken)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401 UNAUTHORIZED");

        assertThat(expiredToken.isRevoked()).isTrue();
        assertThat(anotherToken.isRevoked()).isTrue();

        verify(refreshTokenRepository).findAllByFamilyId(familyId);
        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Contract(value = "_, _, _, _ -> new", pure = true)
    private @NonNull RefreshToken createRefreshToken(String tokenHash, UUID familyId, Instant expiresAt, Instant absoluteExpiresAt) {
        return new RefreshToken(user, tokenHash, familyId, expiresAt, absoluteExpiresAt);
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
