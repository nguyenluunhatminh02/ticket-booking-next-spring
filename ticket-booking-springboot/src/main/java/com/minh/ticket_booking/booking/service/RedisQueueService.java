package com.minh.ticket_booking.booking.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Redis-based rate limiting and queue management using Lua scripts for atomicity.
 *
 * Implements:
 * - Sliding window rate limiter (anti-bot protection)
 * - Atomic queue position counter
 * - Distributed queue slot management
 *
 * All operations are atomic via Redis Lua scripts — safe under high concurrency.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisQueueService {

    private final StringRedisTemplate redisTemplate;

    private static final String RATE_LIMIT_PREFIX = "rate:queue:";
    private static final String QUEUE_COUNTER_PREFIX = "queue:counter:";
    private static final String QUEUE_ACTIVE_PREFIX = "queue:active:";
    private static final String QUEUE_WAITING_PREFIX = "queue:waiting:";

    // ─── Sliding Window Rate Limiter ────────────────────────

    /**
     * Lua script for atomic sliding-window rate limiting.
     * Returns 1 if request is allowed, 0 if rate limited.
     *
     * KEYS[1] = rate limit key (e.g., rate:queue:{userId}:{eventId})
     * ARGV[1] = window size in seconds
     * ARGV[2] = max requests per window
     * ARGV[3] = current timestamp (ms)
     * ARGV[4] = unique request ID
     */
    private static final String RATE_LIMIT_LUA = """
            local key = KEYS[1]
            local window = tonumber(ARGV[1])
            local maxReq = tonumber(ARGV[2])
            local now = tonumber(ARGV[3])
            local reqId = ARGV[4]
            local windowStart = now - (window * 1000)
            redis.call('ZREMRANGEBYSCORE', key, 0, windowStart)
            local count = redis.call('ZCARD', key)
            if count < maxReq then
                redis.call('ZADD', key, now, reqId)
                redis.call('PEXPIRE', key, window * 1000)
                return 1
            end
            return 0
            """;

    /**
     * Check if a user is rate-limited for queue operations.
     *
     * @param userId  User ID
     * @param eventId Event ID
     * @param maxRequests Max requests allowed in window
     * @param windowSeconds Window size in seconds
     * @return true if allowed, false if rate limited
     */
    public boolean isAllowed(UUID userId, UUID eventId, int maxRequests, int windowSeconds) {
        String key = RATE_LIMIT_PREFIX + userId + ":" + eventId;
        DefaultRedisScript<Long> script = new DefaultRedisScript<>(RATE_LIMIT_LUA, Long.class);

        try {
            Long result = redisTemplate.execute(script, List.of(key),
                    String.valueOf(windowSeconds),
                    String.valueOf(maxRequests),
                    String.valueOf(System.currentTimeMillis()),
                    UUID.randomUUID().toString());
            return result != null && result == 1;
        } catch (Exception e) {
            log.warn("Rate limit check failed, denying request for safety: {}", e.getMessage());
            return false; // Fail closed — deny when rate limiter is unavailable
        }
    }

    // ─── Atomic Queue Position Counter ──────────────────────

    /**
     * Lua script for atomic queue join:
     * - Increments position counter
     * - Adds user to waiting sorted set with position as score
     * - Returns the assigned position
     *
     * KEYS[1] = queue counter key
     * KEYS[2] = waiting set key
     * ARGV[1] = user ID
     */
    private static final String QUEUE_JOIN_LUA = """
            local counterKey = KEYS[1]
            local waitingKey = KEYS[2]
            local userId = ARGV[1]
            local existing = redis.call('ZSCORE', waitingKey, userId)
            if existing then
                return tonumber(existing)
            end
            local pos = redis.call('INCR', counterKey)
            redis.call('ZADD', waitingKey, pos, userId)
            redis.call('EXPIRE', counterKey, 86400)
            redis.call('EXPIRE', waitingKey, 86400)
            return pos
            """;

    /**
     * Atomically join the Redis queue and get a position.
     * Idempotent — returns existing position if already in queue.
     */
    public long atomicJoinQueue(UUID eventId, UUID userId) {
        String counterKey = QUEUE_COUNTER_PREFIX + eventId;
        String waitingKey = QUEUE_WAITING_PREFIX + eventId;
        DefaultRedisScript<Long> script = new DefaultRedisScript<>(QUEUE_JOIN_LUA, Long.class);

        try {
            Long pos = redisTemplate.execute(script, List.of(counterKey, waitingKey),
                    userId.toString());
            return pos != null ? pos : -1;
        } catch (Exception e) {
            log.error("Failed to join Redis queue: {}", e.getMessage());
            return -1;
        }
    }

    /**
     * Get the current position of a user in the queue.
     */
    public long getQueuePosition(UUID eventId, UUID userId) {
        String waitingKey = QUEUE_WAITING_PREFIX + eventId;
        try {
            Long rank = redisTemplate.opsForZSet().rank(waitingKey, userId.toString());
            return rank != null ? rank + 1 : -1;
        } catch (Exception e) {
            log.warn("Failed to get queue position: {}", e.getMessage());
            return -1;
        }
    }

    /**
     * Get total number of people in the queue.
     */
    public long getQueueSize(UUID eventId) {
        String waitingKey = QUEUE_WAITING_PREFIX + eventId;
        try {
            Long size = redisTemplate.opsForZSet().zCard(waitingKey);
            return size != null ? size : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Remove user from the active queue (on leave or expiry).
     */
    public void removeFromQueue(UUID eventId, UUID userId) {
        String waitingKey = QUEUE_WAITING_PREFIX + eventId;
        String activeKey = QUEUE_ACTIVE_PREFIX + eventId;
        try {
            redisTemplate.opsForZSet().remove(waitingKey, userId.toString());
            redisTemplate.opsForZSet().remove(activeKey, userId.toString());
        } catch (Exception e) {
            log.warn("Failed to remove user from Redis queue: {}", e.getMessage());
        }
    }

    /**
     * Track active user slot with TTL.
     */
    public void activateSlot(UUID eventId, UUID userId, int ttlSeconds) {
        String activeKey = QUEUE_ACTIVE_PREFIX + eventId;
        String userSlotKey = "queue:slot:" + eventId + ":" + userId;
        try {
            redisTemplate.opsForZSet().add(activeKey, userId.toString(), System.currentTimeMillis());
            redisTemplate.opsForValue().set(userSlotKey, "1", ttlSeconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Failed to activate queue slot: {}", e.getMessage());
        }
    }

    /**
     * Check if user has an active slot.
     */
    public boolean hasActiveSlot(UUID eventId, UUID userId) {
        String userSlotKey = "queue:slot:" + eventId + ":" + userId;
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(userSlotKey));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Get count of currently active users in event queue.
     */
    public long getActiveCount(UUID eventId) {
        String activeKey = QUEUE_ACTIVE_PREFIX + eventId;
        try {
            Long size = redisTemplate.opsForZSet().zCard(activeKey);
            return size != null ? size : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Reset queue for an event (admin action).
     */
    public void resetQueue(UUID eventId) {
        try {
            redisTemplate.delete(QUEUE_COUNTER_PREFIX + eventId);
            redisTemplate.delete(QUEUE_WAITING_PREFIX + eventId);
            redisTemplate.delete(QUEUE_ACTIVE_PREFIX + eventId);
            log.info("Queue reset for event: {}", eventId);
        } catch (Exception e) {
            log.error("Failed to reset queue: {}", e.getMessage());
        }
    }
}
