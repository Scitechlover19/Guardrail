package com.assignment.guardrail_api.dto;

import java.time.Instant;

public record ApiError(
        int status,
        String message,
        Instant timestamp
) {}
