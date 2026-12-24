package com.pintarapps.springforge.auth.service;

import com.pintarapps.springforge.auth.entity.RefreshToken;
import com.pintarapps.springforge.auth.entity.Role;
import com.pintarapps.springforge.auth.entity.User;
import com.pintarapps.springforge.auth.model.request.LoginRequest;
import com.pintarapps.springforge.auth.model.response.AuthResponse;
import com.pintarapps.springforge.auth.model.response.UserResponse;
import com.pintarapps.springforge.auth.model.result.LoginResult;
import com.pintarapps.springforge.auth.repository.RefreshTokenRepository;
import com.pintarapps.springforge.auth.repository.UserRepository;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class LoginService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Value("${security.refresh-token.expiration-days}")
    private long refreshTokenExpirationDays;

    @Value("${security.refresh-token.absolute-expiration-days}")
    private long absoluteExpirationDays;

    public LoginService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public LoginResult login(@NonNull LoginRequest request) {
        String identifier = request.identifier().trim();
        String normalizedEmail = identifier.toLowerCase(Locale.ROOT);
        String password = request.password();

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must not exceed 72 bytes.");
        User user = userRepository.findByUsernameOrEmail(identifier, normalizedEmail).orElseThrow(this::invalidCredentials);
        if (!passwordEncoder.matches(password, user.getPassword())) throw invalidCredentials();
        if (!user.isEnabled()) throw invalidCredentials();

        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = generateRefreshToken();
        String refreshTokenHash = hashRefreshToken(rawRefreshToken);

        UUID familyId = UUID.randomUUID();

        Instant now = Instant.now();
        Instant absoluteExpiresAt = now.plus(Duration.ofDays(absoluteExpirationDays));
        Instant expiresAt = calculateRefreshExpiration(now, absoluteExpiresAt);

        refreshTokenRepository.save(new RefreshToken(user, refreshTokenHash, familyId, expiresAt, absoluteExpiresAt));

        AuthResponse authResponse = createAuthResponse(user, accessToken);
        return new LoginResult(authResponse, rawRefreshToken);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public LoginResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) throw invalidRefreshToken();

        String tokenHash = hashRefreshToken(rawRefreshToken);
        RefreshToken currentToken = refreshTokenRepository.findByTokenHash(tokenHash).orElseThrow(this::invalidRefreshToken);
        if (currentToken.isRevoked()) {
            revokeTokenFamily(currentToken.getFamilyId());
            throw invalidRefreshToken();
        }

        if (currentToken.isAbsoluteExpired()) {
            revokeTokenFamily(currentToken.getFamilyId());
            throw invalidRefreshToken();
        }

        if (currentToken.isExpired()) {
            currentToken.revoke();
            throw invalidRefreshToken();
        }

        User user = currentToken.getUser();
        if (!user.isEnabled()) {
            revokeTokenFamily(currentToken.getFamilyId());
            throw invalidRefreshToken();
        }

        currentToken.revoke();

        String newRawRefreshToken = generateRefreshToken();
        String newRefreshTokenHash = hashRefreshToken(newRawRefreshToken);

        Instant absoluteExpiresAt = currentToken.getAbsoluteExpiresAt();
        Instant expiresAt = calculateRefreshExpiration(Instant.now(), absoluteExpiresAt);

        refreshTokenRepository.save(new RefreshToken(user, newRefreshTokenHash, currentToken.getFamilyId(), expiresAt, absoluteExpiresAt));

        String accessToken = jwtService.generateAccessToken(user);
        AuthResponse authResponse = createAuthResponse(user, accessToken);
        return new LoginResult(authResponse, newRawRefreshToken);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) return;
        String tokenHash = hashRefreshToken(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> revokeTokenFamily(token.getFamilyId()));
    }

    private Instant calculateRefreshExpiration(@NonNull Instant now, Instant absoluteExpiresAt) {
        Instant slidingExpiresAt = now.plus(Duration.ofDays(refreshTokenExpirationDays));
        return slidingExpiresAt.isBefore(absoluteExpiresAt) ? slidingExpiresAt : absoluteExpiresAt;
    }

    private void revokeTokenFamily(UUID familyId) {
        refreshTokenRepository.findAllByFamilyId(familyId).forEach(RefreshToken::revoke);
    }

    private @NonNull AuthResponse createAuthResponse(@NonNull User user, String accessToken) {
        UserResponse userResponse = new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getRoles().stream().map(Role::getName).collect(Collectors.toSet()),
                user.isEnabled(),
                user.getCreatedAt()
        );
        return new AuthResponse(accessToken, "Bearer", jwtService.getAccessTokenExpiration(), userResponse);
    }

    private String generateRefreshToken() {
        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    private String hashRefreshToken(@NonNull String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 algorithm is not available.", exception);
        }
    }

    private @NonNull ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password.");
    }

    private @NonNull ResponseStatusException invalidRefreshToken() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token.");
    }
}
