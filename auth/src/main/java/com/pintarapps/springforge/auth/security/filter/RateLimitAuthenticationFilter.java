package com.pintarapps.springforge.auth.security.filter;

import com.github.benmanes.caffeine.cache.Cache;
import com.pintarapps.springforge.auth.model.response.ApiErrorResponse;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

@Component
public class RateLimitAuthenticationFilter extends OncePerRequestFilter {

    private final Cache<String, Bucket> ipRateLimitCache;
    private final ObjectMapper objectMapper;

    @Value("${security.rate-limit.login.endpoint}")
    private String endpoint;

    @Value("${security.rate-limit.login.capacity}")
    private int capacity;

    @Value("${security.rate-limit.login.refill-duration}")
    private Duration refillDuration;

    public RateLimitAuthenticationFilter(Cache<String, Bucket> ipRateLimitCache, ObjectMapper objectMapper) {
        this.ipRateLimitCache = ipRateLimitCache;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        if (!isLoginRequest(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = request.getRemoteAddr();
        Bucket bucket = ipRateLimitCache.get(clientIp, ignored -> createBucket());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (!probe.isConsumed()) {
            handleRateLimitExceeded(response, probe);
            return;
        }

        response.setHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
        filterChain.doFilter(request, response);
    }

    private boolean isLoginRequest(@NonNull HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod()) && endpoint.equals(request.getServletPath());
    }

    private Bucket createBucket() {
        Bandwidth bandwidth = Bandwidth.builder().capacity(capacity).refillIntervally(capacity, refillDuration).build();
        return Bucket.builder().addLimit(bandwidth).build();
    }

    private void handleRateLimitExceeded(@NonNull HttpServletResponse response, @NonNull ConsumptionProbe probe) throws IOException {
        long retryAfterSeconds = Math.max(1, (probe.getNanosToWaitForRefill() + 999_999_999L) / 1_000_000_000L);

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        ApiErrorResponse apiErrorResponse = new ApiErrorResponse(
                HttpStatus.TOO_MANY_REQUESTS.value(),
                "TOO_MANY_REQUESTS",
                "Too many login attempts. Try again later.",
                Map.of()
        );
        objectMapper.writeValue(response.getWriter(), apiErrorResponse);
    }
}
