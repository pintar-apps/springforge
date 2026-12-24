package com.pintarapps.springforge.auth.security.filter;

import com.github.benmanes.caffeine.cache.Cache;
import com.pintarapps.springforge.auth.model.response.ApiErrorResponse;
import com.pintarapps.springforge.auth.security.config.RateLimitConfig;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final Cache<String, Bucket> ipRateLimitCache;
    private final ObjectMapper objectMapper;
    private final RateLimitConfig rateLimitConfig;

    public RateLimitFilter(Cache<String, Bucket> ipRateLimitCache, ObjectMapper objectMapper, RateLimitConfig rateLimitConfig) {
        this.ipRateLimitCache = ipRateLimitCache;
        this.objectMapper = objectMapper;
        this.rateLimitConfig = rateLimitConfig;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        Map.Entry<String, RateLimitConfig.Limit> matchedPolicy = findPolicy(request);
        if (matchedPolicy == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String policyName = matchedPolicy.getKey();
        RateLimitConfig.Limit policy = matchedPolicy.getValue();

        String clientIp = request.getRemoteAddr();
        String cacheKey = policyName + ":" + clientIp;
        Bucket bucket = ipRateLimitCache.get(cacheKey, ignored -> createBucket(policy));

        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            handleRateLimitExceeded(response, probe, policy);
            return;
        }

        response.setHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
        filterChain.doFilter(request, response);
    }

    private Map.Entry<String, RateLimitConfig.Limit> findPolicy(@NonNull HttpServletRequest request) {
        return rateLimitConfig.limits().entrySet().stream().filter(entry -> {
            RateLimitConfig.Limit limit = entry.getValue();
            return limit.method().equalsIgnoreCase(request.getMethod()) && limit.endpoint().equals(request.getServletPath());
        }).findFirst().orElse(null);
    }

    private Bucket createBucket(RateLimitConfig.@NonNull Limit policy) {
        Bandwidth bandwidth = Bandwidth.builder()
                .capacity(policy.capacity())
                .refillIntervally(policy.capacity(), policy.refillDuration())
                .build();
        return Bucket.builder().addLimit(bandwidth).build();
    }

    private void handleRateLimitExceeded(
            @NonNull HttpServletResponse response,
            @NonNull ConsumptionProbe probe,
            RateLimitConfig.@NonNull Limit policy
    ) throws IOException {
        long retryAfterSeconds = Math.max(1, (probe.getNanosToWaitForRefill() + 999_999_999L) / 1_000_000_000L);

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");

        ApiErrorResponse apiErrorResponse = new ApiErrorResponse(HttpStatus.TOO_MANY_REQUESTS.value(), "TOO_MANY_REQUESTS", policy.errorMessage(), Map.of());
        objectMapper.writeValue(response.getWriter(), apiErrorResponse);
    }
}
