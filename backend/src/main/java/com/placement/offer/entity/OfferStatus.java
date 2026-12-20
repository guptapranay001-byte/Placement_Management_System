package com.placement.offer.entity;

/**
 * Lifecycle states and valid transition checks for placement job offers.
 */
public enum OfferStatus {
    DRAFT,
    PENDING,
    ACCEPTED,
    REJECTED,
    EXPIRED,
    WITHDRAWN;

    public boolean isDraft() {
        return this == DRAFT;
    }

    public boolean canRelease() {
        return this == DRAFT;
    }

    public boolean canWithdraw() {
        return this == DRAFT || this == PENDING;
    }

    public boolean canModifyOfferLetter() {
        return this == DRAFT || this == PENDING;
    }

    public boolean canRespond() {
        return this == PENDING;
    }

    public boolean isTerminal() {
        return this == ACCEPTED || this == REJECTED || this == EXPIRED || this == WITHDRAWN;
    }
}
