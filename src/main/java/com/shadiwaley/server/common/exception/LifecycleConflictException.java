package com.shadiwaley.server.common.exception;

public class LifecycleConflictException extends RuntimeException {

    private final String code;

    public LifecycleConflictException(String message) {
        super(message);
        this.code = "LIFECYCLE_CONFLICT";
    }

    public LifecycleConflictException(String code, String message) {
        super(message);
        this.code = code != null && !code.isBlank() ? code : "LIFECYCLE_CONFLICT";
    }

    public String getCode() {
        return code;
    }
}
