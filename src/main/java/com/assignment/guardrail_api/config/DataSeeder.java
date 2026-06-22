package com.assignment.guardrail_api.config;

import com.assignment.guardrail_api.entity.Bot;
import com.assignment.guardrail_api.entity.User;
import com.assignment.guardrail_api.repository.BotRepository;
import com.assignment.guardrail_api.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final BotRepository botRepository;

    public DataSeeder(UserRepository userRepository, BotRepository botRepository) {
        this.userRepository = userRepository;
        this.botRepository = botRepository;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            log.info("Database already seeded, skipping.");
            return;
        }

        log.info("Seeding database with sample data...");

        userRepository.save(User.builder().username("alice").isPremium(true).build());
        userRepository.save(User.builder().username("bob").isPremium(false).build());
        userRepository.save(User.builder().username("charlie").isPremium(false).build());

        botRepository.save(Bot.builder()
                .name("SummaryBot")
                .personaDescription("I summarize posts concisely.")
                .build());
        botRepository.save(Bot.builder()
                .name("DebateBot")
                .personaDescription("I play devil's advocate on every topic.")
                .build());
        botRepository.save(Bot.builder()
                .name("FactCheckBot")
                .personaDescription("I verify claims with reliable sources.")
                .build());

        // Seed extra bots for the 200-concurrent-bot spam test
        for (int i = 4; i <= 200; i++) {
            botRepository.save(Bot.builder()
                    .name("TestBot_" + i)
                    .personaDescription("Test bot #" + i)
                    .build());
        }

        log.info("Seeded 3 users and 200 bots.");
    }
}
