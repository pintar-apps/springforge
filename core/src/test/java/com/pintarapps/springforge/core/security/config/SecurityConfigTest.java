package com.pintarapps.springforge.core.security.config;

import com.sun.net.httpserver.HttpServer;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "security.jwt.issuer=springforge-auth",
        "security.jwt.audience=springforge-api",
        "security.jwt.jwk-set-uri=http://localhost:18089/.well-known/jwks.json"
})
@AutoConfigureMockMvc
class SecurityConfigTest {

    private static final String ISSUER = "springforge-auth";
    private static final String KEY_ID = "test-key";

    private static HttpServer jwksServer;
    private static RSAKey trustedKey;
    private static RSAKey untrustedKey;

    @Autowired
    private MockMvc mockMvc;

    @BeforeAll
    static void setUp() throws Exception {
        trustedKey = generateRsaKey(KEY_ID);
        untrustedKey = generateRsaKey("untrusted-key");

        jwksServer = HttpServer.create(new InetSocketAddress("localhost", 18089), 0);
        jwksServer.createContext(
                "/.well-known/jwks.json",
                exchange -> {
                    byte[] response = new JWKSet(trustedKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", MediaType.APPLICATION_JSON_VALUE);
                    exchange.sendResponseHeaders(200, response.length);
                    exchange.getResponseBody().write(response);
                    exchange.close();
                }
        );
        jwksServer.start();
    }

    @AfterAll
    static void tearDown() {
        if (jwksServer != null) jwksServer.stop(0);
    }

    @Test
    @DisplayName("Allows access to health endpoint without JWT")
    void allowsHealthEndpointWithoutToken() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Rejects requests without JWT")
    void rejectsUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/api/v1/core/projects")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Accepts valid JWT signed with trusted RSA key")
    void acceptsValidJwt() throws Exception {
        String token = generateToken(trustedKey, ISSUER, Instant.now().plusSeconds(300));
        mockMvc.perform(get("/api/v1/core/projects").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Rejects JWT with invalid signature")
    void rejectsInvalidSignature() throws Exception {
        String token = generateToken(untrustedKey, ISSUER, Instant.now().plusSeconds(300));
        mockMvc.perform(get("/api/v1/core/projects").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Rejects JWT with incorrect issuer")
    void rejectsIncorrectIssuer() throws Exception {
        String token = generateToken(trustedKey, "invalid-issuer", Instant.now().plusSeconds(300));
        mockMvc.perform(get("/api/v1/core/projects").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Rejects expired JWT")
    void rejectsExpiredJwt() throws Exception {
        String token = generateToken(trustedKey, ISSUER, Instant.now().minusSeconds(300));
        mockMvc.perform(get("/api/v1/core/projects").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }

    private static RSAKey generateRsaKey(String keyId) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);

        KeyPair pair = generator.generateKeyPair();
        return new RSAKey.Builder((RSAPublicKey) pair.getPublic()).privateKey((RSAPrivateKey) pair.getPrivate()).keyID(keyId).algorithm(JWSAlgorithm.RS256).build();
    }

    private static String generateToken(@NonNull RSAKey signingKey, String issuer, Instant expiration) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(UUID.randomUUID().toString())
                .audience("springforge-api")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiration))
                .claim("username", "security-test")
                .claim("email", "security-test@example.com")
                .claim("roles", List.of("USER"))
                .build();

        SignedJWT signedJWT = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(), claims);
        signedJWT.sign(new RSASSASigner(signingKey));
        return signedJWT.serialize();
    }
}
