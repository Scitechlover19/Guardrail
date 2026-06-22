package com.assignment.guardrail_api.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final StringRedisTemplate redis;

    /*
     * Lua script for atomic notification throttling.
     * If the user was already notified in the last 15 min, queue the message.
     * Otherwise, mark them as notified and let the caller send it right away.
     *
     * KEYS[1] = user:{id}:notif_cooldown
     * KEYS[2] = user:{id}:pending_notifs
     * KEYS[3] = pending_notif_users  (tracking set for the sweeper)
     * ARGV[1] = the notification message
     * ARGV[2] = userId as string
     *
     * Returns: 1 = send now, 0 = queued for batch
     */
    private static final String NOTIF_THROTTLE_LUA = """
            local cd = redis.call('EXISTS', KEYS[1])
            if cd == 1 then
                redis.call('RPUSH', KEYS[2], ARGV[1])
                redis.call('SADD', KEYS[3], ARGV[2])
                return 0
            end
            redis.call('SETEX', KEYS[1], 900, '1')
            return 1
            """;

    private final DefaultRedisScript<Long> throttleScript;

    public NotificationService(StringRedisTemplate redis) {
        this.redis = redis;

        this.throttleScript = new DefaultRedisScript<>();
        this.throttleScript.setScriptText(NOTIF_THROTTLE_LUA);
        this.throttleScript.setResultType(Long.class);
    }

    /**
     * Called whenever a bot interacts with a user's post.
     * Decides whether to push immediately or batch for later.
     */
    public void handleBotInteraction(Long userId, String botName, Long postId) {
        String cooldownKey = "user:" + userId + ":notif_cooldown";
        String pendingKey  = "user:" + userId + ":pending_notifs";
        String trackingSet = "pending_notif_users";

        String message = botName + " replied to your post (ID: " + postId + ")";

        List<String> keys = Arrays.asList(cooldownKey, pendingKey, trackingSet);
        Long result = redis.execute(throttleScript, keys, message, String.valueOf(userId));

        if (result != null && result == 1) {
            log.info("Push Notification Sent to User {}: {}", userId, message);
        }
        // result == 0 → queued silently, the CRON sweeper picks it up later
    }
}
