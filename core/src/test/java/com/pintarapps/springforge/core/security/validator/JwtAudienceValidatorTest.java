package com.pintarapps.springforge.core.security.validator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JwtAudienceValidatorTest {

    private JwtAudienceValidator validator;

    @BeforeEach
    void setUp() {
        validator = new JwtAudienceValidator("springforge-core");
    }

    @Test
    void shouldAcceptTokenWithCorrectAudience() {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "RS256").claim("aud", List.of("springforge-core")).build();

        assertFalse(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectTokenWithWrongAudience() {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "RS256").claim("aud", List.of("springforge-auth")).build();

        assertTrue(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectTokenWithoutAudience() {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "RS256").claim("sub", "test-user").build();

        assertTrue(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldAcceptTokenWithMultipleAudiencesIncludingCore() {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "RS256").claim("aud", List.of("springforge-core", "another-service")).build();

        assertFalse(validator.validate(jwt).hasErrors());
    }
}
