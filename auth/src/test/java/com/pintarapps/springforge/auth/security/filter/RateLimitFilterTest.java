package com.pintarapps.springforge.auth.security.filter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.pintarapps.springforge.auth.security.config.RateLimitConfig;
import io.github.bucket4j.Bucket;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

import java.io.Writer;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RateLimitFilterTest {

    @Mock
    private ObjectMapper objectMapper;

    private RateLimitFilter rateLimitFilter;

    @BeforeEach
    void setUp() {
        Cache<String, Bucket> cache = Caffeine.newBuilder().build();
        RateLimitConfig config = new RateLimitConfig(Map.of(
                "login",
                new RateLimitConfig.Limit(
                        "POST",
                        "/api/v1/auth/login",
                        1,
                        Duration.ofMinutes(1),
                        "Too many login attempts."
                )
        ));
        rateLimitFilter = new RateLimitFilter(cache, objectMapper, config);
    }

    @Test
    @DisplayName("Allows request within rate limit")
    void doFilter_shouldAllowRequestWithinLimit() throws Exception {
        MockHttpServletRequest request = createRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain filterChain = new MockFilterChain();

        rateLimitFilter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader("X-Rate-Limit-Limit")).isEqualTo("1");
        assertThat(response.getHeader("X-Rate-Limit-Remaining")).isEqualTo("0");
        assertThat(filterChain.getRequest()).isNotNull();
    }

    @Test
    @DisplayName("Rejects request when rate limit is exceeded")
    void doFilter_shouldReturnTooManyRequests() throws Exception {
        MockHttpServletRequest firstRequest = createRequest();
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();

        rateLimitFilter.doFilter(firstRequest, firstResponse, new MockFilterChain());

        MockHttpServletRequest secondRequest = createRequest();
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();

        rateLimitFilter.doFilter(secondRequest, secondResponse, new MockFilterChain());

        assertThat(secondResponse.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(secondResponse.getHeader("Retry-After")).isNotBlank();
        assertThat(secondResponse.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(secondResponse.getHeader("X-Rate-Limit-Remaining")).isEqualTo("0");
        assertThat(secondResponse.getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);

        verify(objectMapper).writeValue(any(Writer.class), any(Object.class));
    }

    @Test
    @DisplayName("Allows request when no rate limit policy matches")
    void doFilter_shouldAllowRequestWithoutMatchingPolicy() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setServletPath("/api/v1/auth/csrf");

        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain filterChain = new MockFilterChain();

        rateLimitFilter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(filterChain.getRequest()).isNotNull();

        verifyNoInteractions(objectMapper);
    }

    private @NonNull MockHttpServletRequest createRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        request.setMethod("POST");
        request.setServletPath("/api/v1/auth/login");
        request.setRemoteAddr("127.0.0.1");

        return request;
    }
}
