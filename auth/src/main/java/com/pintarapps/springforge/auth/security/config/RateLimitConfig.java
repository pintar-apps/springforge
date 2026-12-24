package com.pintarapps.springforge.auth.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;

@ConfigurationProperties(prefix = "security.rate-limit")
public record RateLimitConfig(Map<String, Limit> limits) {
    public record Limit(
            String method,
            String endpoint,
            int capacity,
            Duration refillDuration,
            String errorMessage
    ) {
    }
}
