package com.assignment.guardrail_api.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Set;

@Component
public class NotificationSweeper {

    private static final Logger log = LoggerFactory.getLogger(NotificationSweeper.class);

    private final StringRedisTemplate redis;

    // Atomically grab all pending messages and wipe the list in one shot
    private static final String POP_ALL_LUA = """
            local msgs = redis.call('LRANGE', KEYS[1], 0, -1)
            redis.call('DEL', KEYS[1])
            return msgs
            """;

    private final DefaultRedisScript<List> popAllScript;

    public NotificationSweeper(StringRedisTemplate redis) {
        this.redis = redis;

        this.popAllScript = new DefaultRedisScript<>();
        this.popAllScript.setScriptText(POP_ALL_LUA);
        this.popAllScript.setResultType(List.class);
    }

    @Scheduled(fixedRate = 300_000) // every 5 minutes
    public void sweepPendingNotifications() {
        Set<String> userIds = redis.opsForSet().members("pending_notif_users");
        if (userIds == null || userIds.isEmpty()) {
            return;
        }

        log.info("Notification sweep started — {} users have pending notifications", userIds.size());

        for (String userId : userIds) {
            String pendingKey = "user:" + userId + ":pending_notifs";

            @SuppressWarnings("unchecked")
            List<String> messages = (List<String>) redis.execute(
                    popAllScript,
                    Collections.singletonList(pendingKey)
            );

            if (messages != null && !messages.isEmpty()) {
                String firstBot = extractBotName(messages.get(0));
                int others = messages.size() - 1;

                if (others > 0) {
                    log.info("Summarized Push Notification: {} and {} others interacted with your posts.",
                            firstBot, others);
                } else {
                    log.info("Summarized Push Notification: {} interacted with your posts.", firstBot);
                }
            }

            // Done with this user — remove from tracking set
            redis.opsForSet().remove("pending_notif_users", userId);
        }
    }

    private String extractBotName(String message) {
        // Messages look like "SummaryBot replied to your post (ID: 3)"
        int idx = message.indexOf(" replied");
        return (idx > 0) ? message.substring(0, idx) : "A bot";
    }
}
