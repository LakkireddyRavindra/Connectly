package com.connectly.common.exception;

import java.time.Instant;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

// Keep public messages separate from diagnostics that may contain private data.
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(RequestFailure.class)
    ResponseEntity<Object> failure(RequestFailure ex, HttpServletRequest request) {
        return error(ex.status(), HttpHeaders.EMPTY, request, ex.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<Object> notFound(HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, HttpHeaders.EMPTY, request, "Resource not found.");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception ex, HttpServletRequest request) {
        logger.error("Unexpected request failure: " + ex.getClass().getSimpleName());
        return error(HttpStatus.INTERNAL_SERVER_ERROR, HttpHeaders.EMPTY, request, "An unexpected error occurred.");
    }

    // Preserve MVC's status and headers, including Allow on a 405 response.
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        HttpServletRequest servletRequest = ((ServletWebRequest) request).getRequest();
        if (status.is5xxServerError()) {
            logger.error("MVC request failure: " + ex.getClass().getSimpleName());
            return error(status, headers, servletRequest, "An unexpected error occurred.");
        }
        if (ex instanceof org.springframework.web.server.ResponseStatusException) {
            String message = switch (status.value()) {
                case 401 -> "Invalid credentials.";
                case 409 -> "Username or email unavailable.";
                case 429 -> "Too many login attempts. Try again later.";
                default -> "Request failed.";
            };
            return error(status, headers, servletRequest, message);
        }
        boolean validation = ex instanceof MethodArgumentNotValidException
                || ex instanceof HandlerMethodValidationException;
        return error(status, headers, servletRequest, validation ? "Request validation failed." : "Request failed.");
    }

    private ResponseEntity<Object> error(HttpStatusCode status, HttpHeaders headers,
            HttpServletRequest request, String message) {
        HttpStatus knownStatus = HttpStatus.resolve(status.value());
        String reason = knownStatus == null ? "Error" : knownStatus.getReasonPhrase();
        ApiError body = new ApiError(Instant.now(), status.value(), reason, message, request.getRequestURI());
        return new ResponseEntity<>(body, headers, status);
    }
}
