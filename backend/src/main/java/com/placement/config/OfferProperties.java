package com.placement.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for offer policy rules and secure offer-letter PDF storage.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.offer")
public class OfferProperties {

    /**
     * Whether students may receive multiple offers across placement drives.
     */
    private boolean allowMultipleOffers = true;

    /**
     * Whether a student is permitted to accept more than one offer.
     */
    private boolean allowMultipleAcceptances = false;

    /**
     * Whether accepting an offer automatically rejects the student's remaining PENDING offers.
     */
    private boolean autoRejectOtherPendingOffersOnAccept = false;

    @NotBlank(message = "app.offer.letter-storage-dir must not be blank")
    private String letterStorageDir = "./storage/offer-letters";

    @Positive(message = "app.offer.max-letter-file-size-bytes must be positive")
    private long maxLetterFileSizeBytes = 5_242_880L;

    /**
     * Fixed delay in milliseconds between automated offer-expiry checks.
     */
    @Positive(message = "app.offer.expiry-check-interval-ms must be positive")
    private long expiryCheckIntervalMs = 60_000L;

    /**
     * Enables the background Spring scheduled job that transitions overdue PENDING offers to EXPIRED.
     */
    private boolean expirySchedulerEnabled = true;
}
