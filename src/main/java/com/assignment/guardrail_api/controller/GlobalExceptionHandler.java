package com.assignment.guardrail_api.controller;

import com.assignment.guardrail_api.dto.ApiError;
import com.assignment.guardrail_api.exception.DuplicateLikeException;
import com.assignment.guardrail_api.exception.GuardrailRejectedException;
import com.assignment.guardrail_api.exception.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(GuardrailRejectedException.class)
    public ResponseEntity<ApiError> handleGuardrailRejected(GuardrailRejectedException ex) {
        return buildError(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ResourceNotFoundException ex) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(DuplicateLikeException.class)
    public ResponseEntity<ApiError> handleDuplicateLike(DuplicateLikeException ex) {
        return buildError(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("Validation failed");
        return buildError(HttpStatus.BAD_REQUEST, msg);
    }

    private ResponseEntity<ApiError> buildError(HttpStatus status, String message) {
        ApiError body = new ApiError(status.value(), message, Instant.now());
        return ResponseEntity.status(status).body(body);
    }
}
