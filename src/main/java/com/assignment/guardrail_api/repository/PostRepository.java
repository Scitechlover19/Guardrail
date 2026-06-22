package com.assignment.guardrail_api.repository;

import com.assignment.guardrail_api.entity.Post;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PostRepository extends JpaRepository<Post, Long> {
}
