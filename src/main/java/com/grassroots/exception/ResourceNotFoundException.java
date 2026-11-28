package com.grassroots.exception;

/**
 * Thrown when an expected entity (Trial, Athlete, Scout) cannot be found in the system.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
