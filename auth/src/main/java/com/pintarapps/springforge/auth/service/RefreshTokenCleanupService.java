package com.pintarapps.springforge.auth.service;

import com.pintarapps.springforge.auth.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class RefreshTokenCleanupService {

    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${security.refresh-token.cleanup-retention-days}")
    private long cleanupRetentionDays;

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupExpiredTokens() {
        Instant cutoff = Instant.now().minus(cleanupRetentionDays, ChronoUnit.DAYS);
        refreshTokenRepository.deleteByExpiresAtBeforeOrRevokedAtBefore(cutoff, cutoff);
    }
}
