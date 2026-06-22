package com.assignment.guardrail_api.exception;

public class GuardrailRejectedException extends RuntimeException {

    public GuardrailRejectedException(String message) {
        super(message);
    }
}
