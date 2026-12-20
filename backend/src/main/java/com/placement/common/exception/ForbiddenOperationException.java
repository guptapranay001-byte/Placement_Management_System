package com.placement.common.exception;

/**
 * Thrown when a caller attempts an action their role or account state forbids.
 */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
