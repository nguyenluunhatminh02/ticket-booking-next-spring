package com.minh.ticket_booking.booking.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Redis-backed temporary seat locking service.
 * 
 * When a user selects a seat on the seat map, it is "locked" for 5 minutes.
 * This prevents other users from selecting the same seat while someone is
 * in the process of completing their booking.
 *
 * Redis key patterns:
 * - seat:lock:{eventId}:{seatId} → userId (TTL 5 min)
 * - seat:locks:{eventId} → SET of seatIds currently locked
 * - seat:user:{eventId}:{userId} → SET of seatIds locked by this user
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SeatLockService {

    private final StringRedisTemplate redisTemplate;

    private static final Duration LOCK_TTL = Duration.ofMinutes(5);
    private static final int MAX_LOCKS_PER_USER = 10;

    /**
     * Attempt to lock a seat for a user.
     * Returns true if the lock was acquired, false if already locked by another user.
     */
    public boolean lockSeat(UUID eventId, UUID seatId, String userId) {
        String lockKey = lockKey(eventId, seatId);
        String userLocksKey = userLocksKey(eventId, userId);

        try {
            // Check if already locked by this user (idempotent)
            String currentHolder = redisTemplate.opsForValue().get(lockKey);
            if (userId.equals(currentHolder)) {
                // Refresh TTL
                redisTemplate.expire(lockKey, LOCK_TTL);
                return true;
            }

            // Check if locked by another user
            if (currentHolder != null) {
                return false;
            }

            // Check per-user limit
            Long userLockCount = redisTemplate.opsForSet().size(userLocksKey);
            if (userLockCount != null && userLockCount >= MAX_LOCKS_PER_USER) {
                log.warn("User {} exceeded max seat locks ({}) for event {}", userId, MAX_LOCKS_PER_USER, eventId);
                return false;
            }

            // Set the lock with TTL (atomic via setIfAbsent)
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, userId, LOCK_TTL);
            if (Boolean.TRUE.equals(acquired)) {
                // Track which seats this user has locked
                redisTemplate.opsForSet().add(userLocksKey, seatId.toString());
                redisTemplate.expire(userLocksKey, LOCK_TTL.plusMinutes(1));

                // Track all locked seats for this event
                String eventLocksKey = eventLocksKey(eventId);
                redisTemplate.opsForSet().add(eventLocksKey, seatId.toString());
                redisTemplate.expire(eventLocksKey, LOCK_TTL.plusMinutes(1));

                log.debug("Seat {} locked by user {} for event {}", seatId, userId, eventId);
                return true;
            }

            return false;
        } catch (Exception e) {
            log.error("Failed to lock seat {} for user {}: {}", seatId, userId, e.getMessage());
            return false;
        }
    }

    /**
     * Unlock a seat. Only the user who locked it can unlock it.
     */
    public boolean unlockSeat(UUID eventId, UUID seatId, String userId) {
        String lockKey = lockKey(eventId, seatId);

        try {
            String currentHolder = redisTemplate.opsForValue().get(lockKey);
            if (!userId.equals(currentHolder)) {
                return false;
            }

            redisTemplate.delete(lockKey);
            redisTemplate.opsForSet().remove(userLocksKey(eventId, userId), seatId.toString());
            redisTemplate.opsForSet().remove(eventLocksKey(eventId), seatId.toString());

            log.debug("Seat {} unlocked by user {} for event {}", seatId, userId, eventId);
            return true;
        } catch (Exception e) {
            log.error("Failed to unlock seat {} for user {}: {}", seatId, userId, e.getMessage());
            return false;
        }
    }

    /**
     * Release all seats locked by a user for an event (e.g., on disconnect or checkout).
     */
    public void releaseAllUserLocks(UUID eventId, String userId) {
        String userLocksKey = userLocksKey(eventId, userId);

        try {
            Set<String> seatIds = redisTemplate.opsForSet().members(userLocksKey);
            if (seatIds != null) {
                for (String seatId : seatIds) {
                    String lockKey = lockKey(eventId, UUID.fromString(seatId));
                    String holder = redisTemplate.opsForValue().get(lockKey);
                    if (userId.equals(holder)) {
                        redisTemplate.delete(lockKey);
                        redisTemplate.opsForSet().remove(eventLocksKey(eventId), seatId);
                    }
                }
            }
            redisTemplate.delete(userLocksKey);
            log.info("Released all seat locks for user {} on event {}", userId, eventId);
        } catch (Exception e) {
            log.error("Failed to release locks for user {} on event {}: {}", userId, eventId, e.getMessage());
        }
    }

    /**
     * Check if a seat is locked (by anyone).
     */
    public boolean isSeatLocked(UUID eventId, UUID seatId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(lockKey(eventId, seatId)));
    }

    /**
     * Get the user who locked a seat.
     */
    public String getLockedBy(UUID eventId, UUID seatId) {
        return redisTemplate.opsForValue().get(lockKey(eventId, seatId));
    }

    /**
     * Get all currently locked seats for an event with their holders.
     * Used when a user first opens the seat map to see initial state.
     */
    public Map<String, String> getLockedSeats(UUID eventId) {
        Map<String, String> result = new HashMap<>();
        String eventLocksKey = eventLocksKey(eventId);

        try {
            Set<String> lockedSeatIds = redisTemplate.opsForSet().members(eventLocksKey);
            if (lockedSeatIds != null) {
                for (String seatId : lockedSeatIds) {
                    String holder = redisTemplate.opsForValue().get(lockKey(eventId, UUID.fromString(seatId)));
                    if (holder != null) {
                        result.put(seatId, holder);
                    } else {
                        // Lock expired, clean up set
                        redisTemplate.opsForSet().remove(eventLocksKey, seatId);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Failed to get locked seats for event {}: {}", eventId, e.getMessage());
        }

        return result;
    }

    // === Key builders ===
    private String lockKey(UUID eventId, UUID seatId) {
        return "seat:lock:" + eventId + ":" + seatId;
    }

    private String userLocksKey(UUID eventId, String userId) {
        return "seat:user:" + eventId + ":" + userId;
    }

    private String eventLocksKey(UUID eventId) {
        return "seat:locks:" + eventId;
    }
}
