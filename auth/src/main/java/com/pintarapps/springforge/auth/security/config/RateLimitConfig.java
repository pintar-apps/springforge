package com.pintarapps.springforge.auth.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@ConfigurationProperties(prefix = "security.rate-limit")
public record RateLimitConfig(Map<String, Limit> limits) {

    public RateLimitConfig {

        if (limits == null || limits.isEmpty()) throw new IllegalArgumentException("At least one rate limit policy must be configured.");

        Set<String> policyKeys = new HashSet<>();
        limits.forEach((name, limit) -> {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("Rate limit policy name must not be blank.");
            if (limit == null) throw new IllegalArgumentException("Rate limit policy '" + name + "' must not be null.");

            String policyKey = limit.method() + ":" + limit.endpoint();
            if (!policyKeys.add(policyKey)) {
                throw new IllegalArgumentException("Duplicate rate limit policy for method " + limit.method() + " and endpoint " + limit.endpoint() + ".");
            }
        });
        limits = Map.copyOf(limits);
    }

    public record Limit(String method, String endpoint, int capacity, Duration refillDuration, String errorMessage) {

        public Limit {

            if (method == null || method.isBlank()) throw new IllegalArgumentException("Rate limit method must not be blank.");

            method = method.trim().toUpperCase(Locale.ROOT);
            if (endpoint == null || endpoint.isBlank()) throw new IllegalArgumentException("Rate limit endpoint must not be blank.");

            endpoint = endpoint.trim();
            if (!endpoint.startsWith("/") || endpoint.contains("?")) throw new IllegalArgumentException("Rate limit endpoint must be a valid path starting with '/'.");
            if (capacity <= 0) throw new IllegalArgumentException("Rate limit capacity must be greater than zero.");
            if (refillDuration == null || refillDuration.isZero() || refillDuration.isNegative()) {
                throw new IllegalArgumentException("Rate limit refill duration must be greater than zero.");
            }

            if (errorMessage == null || errorMessage.isBlank()) throw new IllegalArgumentException("Rate limit error message must not be blank.");
            errorMessage = errorMessage.trim();
        }
    }
}
