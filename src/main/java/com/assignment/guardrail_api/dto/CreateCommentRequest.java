package com.assignment.guardrail_api.dto;

import com.assignment.guardrail_api.entity.AuthorType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateCommentRequest(
        @NotNull Long authorId,
        @NotNull AuthorType authorType,
        @NotBlank String content,
        Long parentCommentId   // null means top-level comment on the post
) {}
