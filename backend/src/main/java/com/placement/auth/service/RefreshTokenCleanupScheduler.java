package com.placement.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically removes expired persisted refresh tokens while leaving active sessions untouched.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        prefix = "app.auth.refresh-token-cleanup",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class RefreshTokenCleanupScheduler {

    private final RefreshTokenService refreshTokenService;

    @Scheduled(fixedDelayString = "${app.auth.refresh-token-cleanup.interval-ms:3600000}")
    public void purgeExpiredTokens() {
        try {
            int purgedCount = refreshTokenService.purgeExpiredTokens();
            if (purgedCount > 0) {
                log.info("Purged {} expired refresh token(s)", purgedCount);
            }
        } catch (Exception ex) {
            log.error("Failed to purge expired refresh tokens", ex);
        }
    }
}
