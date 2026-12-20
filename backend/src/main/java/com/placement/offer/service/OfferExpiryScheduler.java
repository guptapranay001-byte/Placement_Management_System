package com.placement.offer.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically transitions overdue PENDING offers to EXPIRED using configured fixed delay.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.offer", name = "expiry-scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class OfferExpiryScheduler {

    private final OfferService offerService;

    @Scheduled(fixedDelayString = "${app.offer.expiry-check-interval-ms:60000}")
    public void expireOverdueOffers() {
        int expiredCount = offerService.expirePendingOffers();
        if (expiredCount > 0) {
            log.info("Transitioned {} overdue PENDING placement offer(s) to EXPIRED", expiredCount);
        }
    }
}
