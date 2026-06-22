package com.assignment.guardrail_api.dto;

import jakarta.validation.constraints.NotNull;

public record LikePostRequest(
        @NotNull Long userId
) {}
