package com.placement.common.exception;

/**
 * Thrown when an uploaded file exceeds the configured maximum allowed size.
 */
public class PayloadTooLargeException extends RuntimeException {

    public PayloadTooLargeException(String message) {
        super(message);
    }
}
