package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.repository.UserDeviceRepository;
import com.minh.ticket_booking.auth.security.JwtTokenProvider;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class TokenService {

    private static final String TOKEN_BLACKLIST_PREFIX = "token:blacklist:";
    private static final String REFRESH_TOKEN_PREFIX = "token:refresh:";
    private static final String USER_SESSIONS_PREFIX = "user:sessions:";
    private static final String DEVICE_TOKEN_PREFIX = "device:token:";

    private final JwtTokenProvider jwtTokenProvider;
    private final RedisTemplate<String, Object> redisTemplate;
    private final RedisTemplate<String, String> stringRedisTemplate;
    private final UserDeviceRepository userDeviceRepository;
    private final SecurityProperties securityProperties;

    public void storeRefreshToken(UUID userId, String deviceId, String refreshToken) {
        String key = REFRESH_TOKEN_PREFIX + userId + ":" + deviceId;
        String tokenId = jwtTokenProvider.getTokenId(refreshToken);

        long expirationMs = jwtTokenProvider.getRefreshTokenExpirationMs();
        stringRedisTemplate.opsForValue().set(key, tokenId, expirationMs, TimeUnit.MILLISECONDS);

        String deviceKey = DEVICE_TOKEN_PREFIX + deviceId;
        stringRedisTemplate.opsForValue().set(deviceKey, tokenId, expirationMs, TimeUnit.MILLISECONDS);

        String sessionsKey = USER_SESSIONS_PREFIX + userId;
        redisTemplate.opsForSet().add(sessionsKey, deviceId);
        redisTemplate.expire(sessionsKey, Duration.ofDays(30));

        log.debug("Stored refresh token for user {} on device {}", userId, deviceId);
    }

    public boolean validateRefreshToken(UUID userId, String deviceId, String refreshToken) {
        String key = REFRESH_TOKEN_PREFIX + userId + ":" + deviceId;
        String storedTokenId = stringRedisTemplate.opsForValue().get(key);

        if (storedTokenId == null) {
            log.warn("No refresh token found for user {} on device {}", userId, deviceId);
            return false;
        }

        String tokenId = jwtTokenProvider.getTokenId(refreshToken);
        if (!storedTokenId.equals(tokenId)) {
            log.warn("Refresh token mismatch for user {} on device {} — possible token theft!", userId, deviceId);
            revokeDeviceSession(userId, deviceId);
            return false;
        }

        return true;
    }

    @Transactional
    public String rotateRefreshToken(UserPrincipal userPrincipal, String deviceId, String oldRefreshToken) {
        blacklistToken(oldRefreshToken);

        String newRefreshToken = jwtTokenProvider.generateRefreshToken(userPrincipal, deviceId);
        storeRefreshToken(userPrincipal.getId(), deviceId, newRefreshToken);
        userDeviceRepository.updateLastActiveAt(userPrincipal.getId(), deviceId, Instant.now());

        log.debug("Rotated refresh token for user {} on device {}", userPrincipal.getId(), deviceId);
        return newRefreshToken;
    }

    public void blacklistToken(String token) {
        try {
            String tokenId = jwtTokenProvider.getTokenId(token);
            long remainingMs = jwtTokenProvider.getRemainingTimeMillis(token);

            if (remainingMs > 0) {
                String key = TOKEN_BLACKLIST_PREFIX + tokenId;
                stringRedisTemplate.opsForValue().set(key, "1", remainingMs, TimeUnit.MILLISECONDS);
                log.debug("Blacklisted token {}", tokenId);
            }
        } catch (Exception e) {
            log.error("Error blacklisting token: {}", e.getMessage());
        }
    }

    public boolean isTokenBlacklisted(String token) {
        try {
            String tokenId = jwtTokenProvider.getTokenId(token);
            String key = TOKEN_BLACKLIST_PREFIX + tokenId;
            return Boolean.TRUE.equals(stringRedisTemplate.hasKey(key));
        } catch (Exception e) {
            log.error("Error checking token blacklist: {}", e.getMessage());
            return false;
        }
    }

    @Transactional
    public void revokeDeviceSession(UUID userId, String deviceId) {
        String refreshKey = REFRESH_TOKEN_PREFIX + userId + ":" + deviceId;
        stringRedisTemplate.delete(refreshKey);

        String deviceKey = DEVICE_TOKEN_PREFIX + deviceId;
        stringRedisTemplate.delete(deviceKey);

        String sessionsKey = USER_SESSIONS_PREFIX + userId;
        redisTemplate.opsForSet().remove(sessionsKey, deviceId);

        userDeviceRepository.deactivateDevice(userId, deviceId);

        log.info("Revoked session for user {} on device {}", userId, deviceId);
    }

    @Transactional
    public void revokeAllSessions(UUID userId) {
        String sessionsKey = USER_SESSIONS_PREFIX + userId;
        var deviceIds = redisTemplate.opsForSet().members(sessionsKey);

        if (deviceIds != null) {
            for (Object deviceId : deviceIds) {
                String did = deviceId.toString();
                stringRedisTemplate.delete(REFRESH_TOKEN_PREFIX + userId + ":" + did);
                stringRedisTemplate.delete(DEVICE_TOKEN_PREFIX + did);
            }
        }

        redisTemplate.delete(sessionsKey);
        userDeviceRepository.deactivateAllDevices(userId);

        log.info("Revoked all sessions for user {}", userId);
    }

    @Transactional
    public void revokeOtherSessions(UUID userId, String currentDeviceId) {
        String sessionsKey = USER_SESSIONS_PREFIX + userId;
        var deviceIds = redisTemplate.opsForSet().members(sessionsKey);

        if (deviceIds != null) {
            for (Object deviceId : deviceIds) {
                String did = deviceId.toString();
                if (!did.equals(currentDeviceId)) {
                    revokeDeviceSession(userId, did);
                }
            }
        }

        log.info("Revoked all other sessions for user {} except device {}", userId, currentDeviceId);
    }

    public int getActiveSessionCount(UUID userId) {
        String sessionsKey = USER_SESSIONS_PREFIX + userId;
        Long count = redisTemplate.opsForSet().size(sessionsKey);
        return count != null ? count.intValue() : 0;
    }

    public boolean canCreateNewSession(UUID userId) {
        int maxDevices = securityProperties.getMaxDevicesPerUser();
        int activeCount = getActiveSessionCount(userId);
        return activeCount < maxDevices;
    }

    public List<String> getActiveDeviceIds(UUID userId) {
        String sessionsKey = USER_SESSIONS_PREFIX + userId;
        var deviceIds = redisTemplate.opsForSet().members(sessionsKey);

        if (deviceIds == null) return List.of();

        return deviceIds.stream().map(Object::toString).toList();
    }
}
