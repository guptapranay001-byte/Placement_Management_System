package com.placement.common.exception;

/**
 * Thrown when creating a resource would violate a uniqueness constraint.
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
