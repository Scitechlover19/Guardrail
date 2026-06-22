package com.assignment.guardrail_api.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

@Service
public class RedisGuardrailService {

    private final StringRedisTemplate redis;

    /*
     * Combined Lua script that atomically enforces BOTH the horizontal cap
     * and the cooldown cap in a single round-trip to Redis.
     *
     * Why a single script? Because Redis executes Lua atomically — no other
     * command can sneak in between our checks and our counter increments.
     * That's what makes the 200-concurrent-bot spam test pass at exactly 100.
     *
     * Returns:
     *   1  → all good, counters updated
     *  -1  → horizontal cap exceeded (100 bot replies on this post)
     *  -2  → cooldown still active for this bot-human pair
     */
    private static final String BOT_COMMENT_GUARD_LUA = """
            local current = redis.call('GET', KEYS[1])
            if current and tonumber(current) >= tonumber(ARGV[1]) then
                return -1
            end
            if ARGV[3] == '1' then
                if redis.call('EXISTS', KEYS[2]) == 1 then
                    return -2
                end
            end
            redis.call('INCR', KEYS[1])
            if ARGV[3] == '1' then
                redis.call('SETEX', KEYS[2], tonumber(ARGV[2]), '1')
            end
            return 1
            """;

    private final DefaultRedisScript<Long> botCommentGuardScript;

    public RedisGuardrailService(StringRedisTemplate redis) {
        this.redis = redis;

        this.botCommentGuardScript = new DefaultRedisScript<>();
        this.botCommentGuardScript.setScriptText(BOT_COMMENT_GUARD_LUA);
        this.botCommentGuardScript.setResultType(Long.class);
    }

    /**
     * Atomically checks horizontal cap + cooldown and commits counters if allowed.
     *
     * @param humanAuthorId null if the post author is a bot (skip cooldown check)
     * @return 1 = allowed, -1 = too many bot replies, -2 = cooldown active
     */
    public long attemptBotComment(Long postId, Long botId, Long humanAuthorId) {
        String botCountKey = "post:" + postId + ":bot_count";
        boolean checkCooldown = (humanAuthorId != null);
        String cooldownKey = checkCooldown
                ? "cooldown:bot_" + botId + ":human_" + humanAuthorId
                : "noop";

        List<String> keys = Arrays.asList(botCountKey, cooldownKey);

        return redis.execute(
                botCommentGuardScript,
                keys,
                "100",                          // ARGV[1]: max bot replies per post
                "600",                          // ARGV[2]: cooldown TTL in seconds (10 min)
                checkCooldown ? "1" : "0"       // ARGV[3]: whether to enforce cooldown
        );
    }

    /**
     * Undo a bot count increment. Only used when the DB save fails
     * after Redis already allowed the comment through.
     */
    public void rollbackBotCount(Long postId) {
        redis.opsForValue().decrement("post:" + postId + ":bot_count");
    }

    /**
     * Bump the real-time virality score for a post.
     * Bot reply = +1, Human like = +20, Human comment = +50.
     */
    public void incrementViralityScore(Long postId, int points) {
        redis.opsForValue().increment("post:" + postId + ":virality_score", points);
    }
}
