package com.pintarapps.springforge.auth.security;

import com.pintarapps.springforge.auth.entity.Role;
import com.pintarapps.springforge.auth.entity.User;
import com.pintarapps.springforge.auth.security.generator.RsaKeyInitializer;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;
    private final RsaKeyInitializer rsaKeyInitializer;
    private final String issuer;

    @Getter
    private final long accessTokenExpiration;

    public JwtService(JwtEncoder jwtEncoder, JwtDecoder jwtDecoder, RsaKeyInitializer rsaKeyInitializer,
            @Value("${security.jwt.issuer}") String issuer, @Value("${security.jwt.access-token-expiration}") long accessTokenExpiration
    ) {
        this.jwtEncoder = jwtEncoder;
        this.jwtDecoder = jwtDecoder;
        this.rsaKeyInitializer = rsaKeyInitializer;
        this.issuer = issuer;
        this.accessTokenExpiration = accessTokenExpiration;
    }

    public String generateAccessToken(@NonNull User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(accessTokenExpiration);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("username", user.getUsername())
                .claim("email", user.getEmail())
                .claim("roles", user.getRoles().stream().map(Role::getName).toList())
                .build();

        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(rsaKeyInitializer.getActiveKid()).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public Jwt decodeToken(String token) {
        return jwtDecoder.decode(token);
    }
}
