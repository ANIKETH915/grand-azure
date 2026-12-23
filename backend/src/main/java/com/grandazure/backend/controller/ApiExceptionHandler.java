package com.grandazure.backend.controller;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Centralized API exception handler that returns consistent, sanitized JSON errors
 * without exposing stack traces, SQL details, internal class names, paths, or secrets.
 */
@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static ResponseEntity<Map<String, Object>> respond(HttpStatusCode status, String message) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .body(Map.of("status", status.value(), "error", message));
    }

    private static String safeMessageForStatus(HttpStatusCode status) {
        int code = status.value();
        return switch (code) {
            case 400 -> "Please check the provided details and try again.";
            case 401 -> "Authentication required or credentials are invalid.";
            case 403 -> "Access denied.";
            case 404 -> "The requested resource could not be found.";
            case 405 -> "Request method is not supported.";
            case 409 -> "The request conflicts with existing data.";
            case 415 -> "Unsupported content type.";
            case 429 -> "Too many requests. Please wait a moment and try again.";
            case 502, 503 -> "The service is temporarily unavailable. Please try again.";
            case 504 -> "The request timed out. Please try again.";
            default -> code >= 500
                    ? "An unexpected error occurred. Please try again later."
                    : "The request could not be completed.";
        };
    }

    /**
     * Business rules give a short, hand-written reason that tells the user what to correct.
     * Framework subclasses, server errors and sign-in failures keep the generic text.
     */
    private static String reasonOrDefault(ResponseStatusException ex, HttpStatusCode status) {
        String reason = ex.getReason();
        boolean ownReason = ex.getClass() == ResponseStatusException.class && reason != null && !reason.isBlank();
        return ownReason && status.is4xxClientError() && status.value() != 401 ? reason : safeMessageForStatus(status);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        HttpStatusCode status = ex.getStatusCode();
        if (status.is5xxServerError()) {
            log.warn("API request failed with status {}", status.value());
        }
        return respond(status, reasonOrDefault(ex, status));
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            IllegalArgumentException.class
    })
    public ResponseEntity<Map<String, Object>> handleBadRequest(Exception ex) {
        log.debug("Invalid API request rejected ({})", ex.getClass().getSimpleName());
        return respond(HttpStatus.BAD_REQUEST, safeMessageForStatus(HttpStatus.BAD_REQUEST));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return respond(HttpStatus.METHOD_NOT_ALLOWED, safeMessageForStatus(HttpStatus.METHOD_NOT_ALLOWED));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleUnsupportedMedia(HttpMediaTypeNotSupportedException ex) {
        return respond(HttpStatus.UNSUPPORTED_MEDIA_TYPE, safeMessageForStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(NoResourceFoundException ex) {
        return respond(HttpStatus.NOT_FOUND, safeMessageForStatus(HttpStatus.NOT_FOUND));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, Object>> handleAuthentication(AuthenticationException ex) {
        return respond(HttpStatus.UNAUTHORIZED, safeMessageForStatus(HttpStatus.UNAUTHORIZED));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return respond(HttpStatus.FORBIDDEN, safeMessageForStatus(HttpStatus.FORBIDDEN));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(DataIntegrityViolationException ex) {
        log.warn("Data integrity conflict ({})", ex.getClass().getSimpleName());
        return respond(HttpStatus.CONFLICT, safeMessageForStatus(HttpStatus.CONFLICT));
    }

    @ExceptionHandler({
            DataAccessResourceFailureException.class,
            TransientDataAccessException.class,
            RecoverableDataAccessException.class,
            CannotCreateTransactionException.class
    })
    public ResponseEntity<Map<String, Object>> handleDatabaseUnavailable(Exception ex) {
        log.warn("Database temporarily unavailable ({})", ex.getClass().getSimpleName());
        return respond(HttpStatus.SERVICE_UNAVAILABLE, safeMessageForStatus(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception ex) {
        log.error("Unhandled API exception ({})", ex.getClass().getSimpleName());
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, safeMessageForStatus(HttpStatus.INTERNAL_SERVER_ERROR));
    }
}
