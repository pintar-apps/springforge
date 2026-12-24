package com.pintarapps.springforge.core.security.validator;

import org.jspecify.annotations.NonNull;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

public class JwtAudienceValidator implements OAuth2TokenValidator<Jwt> {

    private final String requiredAudience;

    public JwtAudienceValidator(String requiredAudience) {
        this.requiredAudience = requiredAudience;
    }

    @Override
    public @NonNull OAuth2TokenValidatorResult validate(@NonNull Jwt jwt) {
        List<String> audiences = jwt.getAudience();
        if (audiences != null && audiences.contains(requiredAudience)) return OAuth2TokenValidatorResult.success();
        OAuth2Error error = new OAuth2Error("invalid_token", "The required audience is missing from the JWT.", null);
        return OAuth2TokenValidatorResult.failure(error);
    }
}
