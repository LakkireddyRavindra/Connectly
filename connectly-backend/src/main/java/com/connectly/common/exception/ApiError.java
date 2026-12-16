package com.connectly.common.exception;

import java.time.Instant;

// A fixed response shape keeps exception objects out of client JSON.
public record ApiError(Instant timestamp, int status, String error, String message, String path) {
}
