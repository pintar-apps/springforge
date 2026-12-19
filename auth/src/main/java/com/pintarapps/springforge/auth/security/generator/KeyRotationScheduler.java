package com.pintarapps.springforge.auth.security.generator;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
public class KeyRotationScheduler {

    private final RsaKeyInitializer rsaKeyInitializer;
    private final Duration rotationInterval;
    private final Duration keyRetentionPeriod;

    public KeyRotationScheduler(
            RsaKeyInitializer rsaKeyInitializer,
            @Value("${security.jwt.rotation-interval:30d}") Duration rotationInterval,
            @Value("${security.jwt.key-retention-period:PT20M}") Duration keyRetentionPeriod
    ) {
        this.rsaKeyInitializer = rsaKeyInitializer;
        this.rotationInterval = rotationInterval;
        this.keyRetentionPeriod = keyRetentionPeriod;
    }

    @Scheduled(fixedDelayString = "${security.jwt.rotation-check-interval:PT1H}")
    public void checkKeyRotation() {
        try {
            boolean rotated = rsaKeyInitializer.rotateKey(rotationInterval);
            if (rotated) log.info("RSA key rotation completed. New active kid: {}", rsaKeyInitializer.getActiveKid());
        } catch (Exception exception) {
            log.error("Scheduled RSA key rotation failed.", exception);
        }
    }

    @Scheduled(fixedDelayString = "${security.jwt.cleanup-check-interval:PT1M}")
    public void cleanupRetiredKeys() {
        try {
            int deletedKeys = rsaKeyInitializer.cleanupRetiredKeys(keyRetentionPeriod);
            if (deletedKeys > 0) log.info("RSA key cleanup completed. Removed {} old key(s).", deletedKeys);
        } catch (Exception exception) {
            log.error("Scheduled RSA key cleanup failed.", exception);
        }
    }
}
