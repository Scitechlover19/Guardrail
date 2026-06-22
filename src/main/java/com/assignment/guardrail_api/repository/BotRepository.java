package com.assignment.guardrail_api.repository;

import com.assignment.guardrail_api.entity.Bot;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BotRepository extends JpaRepository<Bot, Long> {
}
