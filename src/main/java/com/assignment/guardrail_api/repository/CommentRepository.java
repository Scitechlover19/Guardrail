package com.assignment.guardrail_api.repository;

import com.assignment.guardrail_api.entity.AuthorType;
import com.assignment.guardrail_api.entity.Comment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    long countByPostIdAndAuthorType(Long postId, AuthorType authorType);
}
