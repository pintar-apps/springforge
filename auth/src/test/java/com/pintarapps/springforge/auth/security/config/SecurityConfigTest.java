package com.pintarapps.springforge.auth.security.config;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.pintarapps.springforge.auth.security.generator.RsaKeyInitializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RsaKeyInitializer rsaKeyInitializer;

    @Value("${security.jwt.issuer}")
    private String issuer;

    @Value("${security.jwt.audience}")
    private String audience;

    @Test
    @DisplayName("Allows access to public CSRF endpoint without JWT")
    void security_shouldAllowPublicCsrfEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Rejects access to protected endpoint without JWT")
    void security_shouldRejectRequestWithoutJwt() throws Exception {
        mockMvc.perform(get("/api/v1/auth/protected-test")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Rejects request with invalid JWT")
    void security_shouldRejectInvalidJwt() throws Exception {
        mockMvc.perform(get("/api/v1/auth/protected-test").header("Authorization", "Bearer invalid.jwt.token")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Rejects request with incorrect JWT issuer")
    void security_shouldRejectIncorrectIssuer() throws Exception {
        String token = generateToken("incorrect-issuer", Instant.now().plusSeconds(600));
        mockMvc.perform(get("/api/v1/auth/protected-test").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Rejects expired JWT")
    void security_shouldRejectExpiredJwt() throws Exception {
        String token = generateToken(issuer, Instant.now().minusSeconds(600));
        mockMvc.perform(get("/api/v1/auth/protected-test").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Rejects POST request without CSRF token")
    void security_shouldRejectPostWithoutCsrfToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON)).andExpect(status().isForbidden());
    }

    private String generateToken(String tokenIssuer, Instant expiration) throws Exception {
        Instant now = Instant.now();

        RSAKey signingKey = rsaKeyInitializer.getRsaKey();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(tokenIssuer)
                .subject(UUID.randomUUID().toString())
                .audience(audience)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiration))
                .claim("username", "testuser")
                .claim("email", "test@example.com")
                .claim("roles", List.of("USER"))
                .build();

        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKeyInitializer.getActiveKid()).type(JOSEObjectType.JWT).build();
        SignedJWT signedJWT = new SignedJWT(header, claims);
        signedJWT.sign(new RSASSASigner(signingKey));

        return signedJWT.serialize();
    }
}
