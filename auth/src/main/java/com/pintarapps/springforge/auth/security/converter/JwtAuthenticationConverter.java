package com.pintarapps.springforge.auth.security.converter;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NonNull;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
public class JwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final Pattern ROLE_NAME_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{0,49}$");

    @Override
    public AbstractAuthenticationToken convert(@NonNull Jwt jwt) {
        String subject = jwt.getSubject();
        List<String> roles = jwt.getClaimAsStringList("roles");

        if (subject == null || roles == null || roles.isEmpty()) throw invalidToken();
        try {
            UUID.fromString(subject);
        } catch (IllegalArgumentException exception) {
            throw invalidToken();
        }

        if (roles.stream().anyMatch(role -> role == null || !ROLE_NAME_PATTERN.matcher(role).matches())) throw invalidToken();
        Collection<SimpleGrantedAuthority> authorities = roles.stream().distinct()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
        return new JwtAuthenticationToken(jwt, authorities, subject);
    }

    @Contract(" -> new")
    private @NonNull OAuth2AuthenticationException invalidToken() {
        return new OAuth2AuthenticationException(new OAuth2Error("invalid_token", "JWT contains invalid claims.", null));
    }
}
