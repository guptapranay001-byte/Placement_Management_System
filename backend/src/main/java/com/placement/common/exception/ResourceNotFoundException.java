package com.placement.common.exception;

/**
 * Thrown when a requested domain record cannot be found.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
