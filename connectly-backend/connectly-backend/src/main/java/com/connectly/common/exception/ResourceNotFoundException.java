package com.connectly.common.exception;

// Services can signal a missing resource without depending on HTTP.
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
