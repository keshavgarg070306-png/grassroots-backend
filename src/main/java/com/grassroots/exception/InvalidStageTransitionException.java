package com.grassroots.exception;

/**
 * Thrown when a requested pipeline stage transition violates the defined stage progression state machine.
 */
public class InvalidStageTransitionException extends RuntimeException {

    public InvalidStageTransitionException(String message) {
        super(message);
    }
}
