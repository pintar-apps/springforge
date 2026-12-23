package com.pintarapps.springforge.auth.security.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.pintarapps.springforge.auth.security.filter.RateLimitAuthenticationFilter;
import io.github.bucket4j.Bucket;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class CacheConfig {

    @Bean
    public Cache<String, Bucket> ipRateLimitCache() {
        return Caffeine.newBuilder().expireAfterAccess(Duration.ofMinutes(15)).maximumSize(10_000).build();
    }

    @Bean
    public FilterRegistrationBean<RateLimitAuthenticationFilter> rateLimitFilterRegistration(RateLimitAuthenticationFilter filter) {
        FilterRegistrationBean<RateLimitAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
