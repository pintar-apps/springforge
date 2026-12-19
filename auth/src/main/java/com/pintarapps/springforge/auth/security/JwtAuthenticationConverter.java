package com.pintarapps.springforge.auth.security;

import org.jspecify.annotations.NonNull;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Component
public class JwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(@NonNull Jwt jwt) {

        String subject = jwt.getSubject();
        String role = jwt.getClaimAsString("role");

        if (subject == null || role == null) throw new IllegalArgumentException("JWT is missing required claims.");
        try {
            UUID.fromString(subject);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("JWT subject must be a valid UUID.", exception);
        }

        if (!role.equals("USER") && !role.equals("ADMIN")) throw new IllegalArgumentException("JWT contains an invalid role.");
        Collection<SimpleGrantedAuthority> authorities = List.of(
                new SimpleGrantedAuthority("ROLE_" + role)
        );
        return new JwtAuthenticationToken(jwt, authorities, subject);
    }
}
