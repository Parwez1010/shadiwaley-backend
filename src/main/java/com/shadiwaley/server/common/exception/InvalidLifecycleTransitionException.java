package com.shadiwaley.server.common.exception;

public class InvalidLifecycleTransitionException extends RuntimeException {

    private final String code;

    public InvalidLifecycleTransitionException(String message) {
        super(message);
        this.code = "INVALID_LIFECYCLE_TRANSITION";
    }

    public InvalidLifecycleTransitionException(String code, String message) {
        super(message);
        this.code = code != null && !code.isBlank() ? code : "INVALID_LIFECYCLE_TRANSITION";
    }

    public String getCode() {
        return code;
    }
}
