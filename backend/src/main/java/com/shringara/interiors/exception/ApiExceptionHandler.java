package com.shringara.interiors.exception;

import com.shringara.interiors.dto.ApiError;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import jakarta.persistence.EntityNotFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return error(HttpStatus.BAD_REQUEST, "Request validation failed.", fields, "VALIDATION_FAILED");
    }
    @ExceptionHandler(PaymentFlowException.class)
    ResponseEntity<ApiError> payment(PaymentFlowException ex) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        return error(status, ex.getReason(), Map.of(), ex.getCode());
    }
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiError> status(ResponseStatusException ex) { return error(HttpStatus.valueOf(ex.getStatusCode().value()), ex.getReason(), Map.of(), "REQUEST_FAILED"); }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> conflict(DataIntegrityViolationException ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String constraintName = null;
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                constraintName = violation.getConstraintName();
                break;
            }
        }
        log.error("Data integrity failure: exceptionClass={}, exceptionMessage={}, rootCauseClass={}, rootCauseMessage={}, constraintName={}",
                ex.getClass().getName(), ex.getMessage(), root.getClass().getName(), root.getMessage(), constraintName);
        return error(HttpStatus.CONFLICT, "The operation conflicts with existing data or a database constraint.", Map.of(), "DATA_CONFLICT");
    }
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> databaseUnavailable(DataAccessException ex, HttpServletRequest request) {
        log.error("Database request failed: method={} path={} exceptionClass={}",
                request.getMethod(), request.getRequestURI(), ex.getClass().getName(), ex);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "The database is temporarily unavailable. Please try again.", Map.of(), "DATABASE_UNAVAILABLE");
    }
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ApiError> configuration(IllegalStateException ex) { return error(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), Map.of(), "SERVICE_UNAVAILABLE"); }
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> invalidArgument(IllegalArgumentException ex) { return error(HttpStatus.BAD_REQUEST, ex.getMessage(), Map.of(), "INVALID_ARGUMENT"); }
    @ExceptionHandler(EntityNotFoundException.class)
    ResponseEntity<ApiError> notFound(EntityNotFoundException ex) { return error(HttpStatus.NOT_FOUND, ex.getMessage(), Map.of(), "NOT_FOUND"); }
    private ResponseEntity<ApiError> error(HttpStatus status, String message, Map<String, String> fields, String code) {
        return ResponseEntity.status(status).body(new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message, fields, code));
    }
}
