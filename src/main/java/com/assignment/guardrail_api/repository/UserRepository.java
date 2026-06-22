package com.assignment.guardrail_api.repository;

import com.assignment.guardrail_api.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
}
