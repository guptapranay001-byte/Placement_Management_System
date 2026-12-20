package com.placement.common.exception;

/**
 * Thrown when a refresh token is missing, invalid, expired, or revoked.
 */
public class TokenRefreshException extends RuntimeException {

    public TokenRefreshException(String message) {
        super(message);
    }
}
