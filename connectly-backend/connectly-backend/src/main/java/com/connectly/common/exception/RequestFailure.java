package com.connectly.common.exception;

import org.springframework.http.HttpStatus;

// Only fixed, client-safe explanations belong in this exception.
public class RequestFailure extends RuntimeException {
    private final HttpStatus status;

    public RequestFailure(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
