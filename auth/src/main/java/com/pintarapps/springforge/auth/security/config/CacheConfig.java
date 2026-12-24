package com.pintarapps.springforge.auth.security.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.pintarapps.springforge.auth.security.filter.RateLimitFilter;
import io.github.bucket4j.Bucket;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(RateLimitConfig.class)
public class CacheConfig {

    private final RateLimitConfig rateLimitConfig;

    public CacheConfig(RateLimitConfig rateLimitConfig) {
        this.rateLimitConfig = rateLimitConfig;
    }

    @Bean
    public Cache<String, Bucket> ipRateLimitCache() {
        Duration cacheExpiration = rateLimitConfig.limits().values().stream()
                .map(RateLimitConfig.Limit::refillDuration)
                .max(Duration::compareTo)
                .orElse(Duration.ofHours(1))
                .multipliedBy(2);
        return Caffeine.newBuilder().expireAfterAccess(cacheExpiration).maximumSize(10_000).build();
    }

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter rateLimitFilter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(rateLimitFilter);
        registration.setEnabled(false);
        return registration;
    }
}
