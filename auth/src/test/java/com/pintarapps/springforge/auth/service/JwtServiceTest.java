package com.pintarapps.springforge.auth.service;

import com.pintarapps.springforge.auth.entity.Role;
import com.pintarapps.springforge.auth.entity.User;
import com.pintarapps.springforge.auth.security.generator.RsaKeyInitializer;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtServiceTest {

    @Mock
    private JwtEncoder jwtEncoder;

    @Mock
    private RsaKeyInitializer rsaKeyInitializer;

    private JwtService jwtService;
    private User user;

    private static final String ISSUER = "springforge-auth";
    private static final String AUDIENCE = "springforge-api";
    private static final String KEY_ID = "test-key";
    private static final long ACCESS_TOKEN_EXPIRATION = 600L;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(jwtEncoder, rsaKeyInitializer, ISSUER, AUDIENCE, ACCESS_TOKEN_EXPIRATION);
        user = new User("testuser", "test@example.com", "encoded-password", new Role("USER"));
        user.setId(UUID.randomUUID());
    }

    private @NonNull Jwt createEncodedJwt() {
        Instant now = Instant.now();
        return Jwt.withTokenValue("signed-jwt")
                .header("alg", "RS256")
                .header("kid", KEY_ID)
                .claim("iss", ISSUER)
                .claim("sub", user.getId().toString())
                .claim("aud", AUDIENCE)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(ACCESS_TOKEN_EXPIRATION))
                .build();
    }

    private void mockJwtEncoder() {
        when(rsaKeyInitializer.getActiveKid()).thenReturn(KEY_ID);
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(createEncodedJwt());
    }

    @Test
    @DisplayName("Generates access token successfully")
    void generateAccessToken_shouldGenerateToken() {
        mockJwtEncoder();
        String result = jwtService.generateAccessToken(user);

        assertThat(result).isEqualTo("signed-jwt");

        verify(jwtEncoder).encode(any(JwtEncoderParameters.class));
    }

    @Test
    @DisplayName("Includes correct issuer and audience claims")
    void generateAccessToken_shouldIncludeIssuerAndAudience() {
        mockJwtEncoder();

        jwtService.generateAccessToken(user);

        ArgumentCaptor<JwtEncoderParameters> captor = ArgumentCaptor.forClass(JwtEncoderParameters.class);

        verify(jwtEncoder).encode(captor.capture());

        var claims = captor.getValue().getClaims();

        assertThat((String) claims.getClaim("iss")).isEqualTo(ISSUER);
        assertThat(claims.getAudience()).containsExactly(AUDIENCE);
    }

    @Test
    @DisplayName("Includes correct subject and user claims")
    void generateAccessToken_shouldIncludeUserClaims() {
        mockJwtEncoder();

        jwtService.generateAccessToken(user);

        ArgumentCaptor<JwtEncoderParameters> captor = ArgumentCaptor.forClass(JwtEncoderParameters.class);

        verify(jwtEncoder).encode(captor.capture());

        var claims = captor.getValue().getClaims();

        assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        assertThat(claims.getClaimAsString("username")).isEqualTo("testuser");
        assertThat(claims.getClaimAsString("email")).isEqualTo("test@example.com");
        assertThat(claims.getClaimAsStringList("roles")).containsExactly("USER");
    }

    @Test
    @DisplayName("Sets correct expiration time")
    void generateAccessToken_shouldSetExpiration() {
        mockJwtEncoder();

        Instant before = Instant.now();
        jwtService.generateAccessToken(user);
        Instant after = Instant.now();

        ArgumentCaptor<JwtEncoderParameters> captor = ArgumentCaptor.forClass(JwtEncoderParameters.class);

        verify(jwtEncoder).encode(captor.capture());

        var claims = captor.getValue().getClaims();

        assertThat(claims.getIssuedAt()).isNotNull();
        assertThat(claims.getIssuedAt()).isBetween(before, after);
        assertThat(claims.getExpiresAt()).isEqualTo(claims.getIssuedAt().plusSeconds(ACCESS_TOKEN_EXPIRATION));
    }

    @Test
    @DisplayName("Uses RS256 signature and active key identifier")
    void generateAccessToken_shouldUseCorrectSigningKey() {
        mockJwtEncoder();

        jwtService.generateAccessToken(user);

        ArgumentCaptor<JwtEncoderParameters> captor = ArgumentCaptor.forClass(JwtEncoderParameters.class);

        verify(jwtEncoder).encode(captor.capture());

        assertThat(captor.getValue().getJwsHeader()).isNotNull();
        assertThat(captor.getValue().getJwsHeader().getAlgorithm()).isEqualTo(SignatureAlgorithm.RS256);
        assertThat(captor.getValue().getJwsHeader().getKeyId()).isEqualTo(KEY_ID);
    }

    @Test
    @DisplayName("Returns configured access token expiration")
    void getAccessTokenExpiration_shouldReturnConfiguredValue() {
        assertThat(jwtService.getAccessTokenExpiration()).isEqualTo(ACCESS_TOKEN_EXPIRATION);
    }
}
