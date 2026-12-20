package com.placement.common.exception;

/**
 * Thrown when client input fails business validation rules.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
