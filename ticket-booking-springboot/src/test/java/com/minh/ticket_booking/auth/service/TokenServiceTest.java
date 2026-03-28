package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.repository.UserDeviceRepository;
import com.minh.ticket_booking.auth.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TokenService Unit Tests")
class TokenServiceTest {

    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private RedisTemplate<String, Object> redisTemplate;
    @Mock private RedisTemplate<String, String> stringRedisTemplate;
    @Mock private UserDeviceRepository userDeviceRepository;
    @Mock private SecurityProperties securityProperties;

    private TokenService tokenService;

    private UUID userId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        // Manual construction to avoid @InjectMocks ambiguity with two RedisTemplate types
        tokenService = new TokenService(jwtTokenProvider, redisTemplate, stringRedisTemplate,
                userDeviceRepository, securityProperties);
    }

    // ==================== BLACKLIST TOKEN ====================
    @Nested
    @DisplayName("Blacklist Token")
    class BlacklistTokenTests {

        @Test
        @DisplayName("Should blacklist token with remaining TTL")
        void blacklistToken_ShouldStoreInRedis() {
            String token = "test-access-token";
            ValueOperations<String, String> valueOps = mock(ValueOperations.class);

            when(jwtTokenProvider.getTokenId(token)).thenReturn("token-id-123");
            when(jwtTokenProvider.getRemainingTimeMillis(token)).thenReturn(600000L);
            when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);

            tokenService.blacklistToken(token);

            verify(valueOps).set(
                    eq("token:blacklist:token-id-123"),
                    eq("1"),
                    eq(600000L),
                    eq(TimeUnit.MILLISECONDS));
        }
    }

    // ==================== IS TOKEN BLACKLISTED ====================
    @Nested
    @DisplayName("Is Token Blacklisted")
    class IsTokenBlacklistedTests {

        @Test
        @DisplayName("Should return true for blacklisted token")
        void isTokenBlacklisted_WhenBlacklisted_ShouldReturnTrue() {
            when(jwtTokenProvider.getTokenId("token")).thenReturn("id-1");
            when(stringRedisTemplate.hasKey("token:blacklist:id-1")).thenReturn(true);

            assertThat(tokenService.isTokenBlacklisted("token")).isTrue();
        }

        @Test
        @DisplayName("Should return false for non-blacklisted token")
        void isTokenBlacklisted_WhenNotBlacklisted_ShouldReturnFalse() {
            when(jwtTokenProvider.getTokenId("token")).thenReturn("id-1");
            when(stringRedisTemplate.hasKey("token:blacklist:id-1")).thenReturn(false);

            assertThat(tokenService.isTokenBlacklisted("token")).isFalse();
        }
    }

    // ==================== REVOKE ALL SESSIONS ====================
    @Nested
    @DisplayName("Revoke All Sessions")
    class RevokeAllSessionsTests {

        @Test
        @DisplayName("Should revoke all sessions and deactivate devices")
        void revokeAllSessions_ShouldDeleteAllRedisKeysAndDeactivateDevices() {
            String sessionsKey = "user:sessions:" + userId;
            Set<Object> deviceIds = Set.of("device-1", "device-2");
            SetOperations<String, Object> setOps = mock(SetOperations.class);

            when(redisTemplate.opsForSet()).thenReturn(setOps);
            when(setOps.members(sessionsKey)).thenReturn(deviceIds);

            tokenService.revokeAllSessions(userId);

            verify(stringRedisTemplate).delete("token:refresh:" + userId + ":device-1");
            verify(stringRedisTemplate).delete("device:token:device-1");
            verify(stringRedisTemplate).delete("token:refresh:" + userId + ":device-2");
            verify(stringRedisTemplate).delete("device:token:device-2");
            verify(redisTemplate).delete(sessionsKey);
            verify(userDeviceRepository).deactivateAllDevices(userId);
        }

        @Test
        @DisplayName("Should handle empty sessions gracefully")
        void revokeAllSessions_WhenNoSessions_ShouldStillDeactivateDevices() {
            SetOperations<String, Object> setOps = mock(SetOperations.class);
            when(redisTemplate.opsForSet()).thenReturn(setOps);
            when(setOps.members(anyString())).thenReturn(null);

            tokenService.revokeAllSessions(userId);

            verify(redisTemplate).delete("user:sessions:" + userId);
            verify(userDeviceRepository).deactivateAllDevices(userId);
        }
    }

    // ==================== REVOKE DEVICE SESSION ====================
    @Nested
    @DisplayName("Revoke Device Session")
    class RevokeDeviceSessionTests {

        @Test
        @DisplayName("Should revoke single device session")
        void revokeDeviceSession_ShouldDeleteDeviceRedisKeys() {
            SetOperations<String, Object> setOps = mock(SetOperations.class);
            when(redisTemplate.opsForSet()).thenReturn(setOps);

            tokenService.revokeDeviceSession(userId, "device-1");

            verify(stringRedisTemplate).delete("token:refresh:" + userId + ":device-1");
            verify(stringRedisTemplate).delete("device:token:device-1");
            verify(setOps).remove("user:sessions:" + userId, "device-1");
            verify(userDeviceRepository).deactivateDevice(userId, "device-1");
        }
    }

    // ==================== VALIDATE REFRESH TOKEN ====================
    @Nested
    @DisplayName("Validate Refresh Token")
    class ValidateRefreshTokenTests {

        @Test
        @DisplayName("Should return true for valid refresh token")
        void validateRefreshToken_WhenValid_ShouldReturnTrue() {
            String deviceId = "device-1";
            String token = "refresh-token";
            String refreshKey = "token:refresh:" + userId + ":" + deviceId;
            ValueOperations<String, String> valueOps = mock(ValueOperations.class);

            when(jwtTokenProvider.getTokenId(token)).thenReturn("token-id-1");
            when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
            when(valueOps.get(refreshKey)).thenReturn("token-id-1");

            assertThat(tokenService.validateRefreshToken(userId, deviceId, token)).isTrue();
        }

        @Test
        @DisplayName("Should return false when no stored token exists")
        void validateRefreshToken_WhenNoStored_ShouldReturnFalse() {
            ValueOperations<String, String> valueOps = mock(ValueOperations.class);
            when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
            when(valueOps.get(anyString())).thenReturn(null);

            assertThat(tokenService.validateRefreshToken(userId, "device-1", "token")).isFalse();
        }

        @Test
        @DisplayName("Should return false and revoke on token mismatch (theft detection)")
        void validateRefreshToken_WhenMismatch_ShouldRevokeAndReturnFalse() {
            String deviceId = "device-1";
            String token = "stolen-token";
            String refreshKey = "token:refresh:" + userId + ":" + deviceId;
            ValueOperations<String, String> valueOps = mock(ValueOperations.class);
            SetOperations<String, Object> setOps = mock(SetOperations.class);

            when(jwtTokenProvider.getTokenId(token)).thenReturn("stolen-id");
            when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
            when(valueOps.get(refreshKey)).thenReturn("real-token-id");
            when(redisTemplate.opsForSet()).thenReturn(setOps);

            assertThat(tokenService.validateRefreshToken(userId, deviceId, token)).isFalse();

            // Should trigger theft detection - revoke device session
            verify(userDeviceRepository).deactivateDevice(userId, deviceId);
        }
    }

    // ==================== ACTIVE SESSION COUNT ====================
    @Nested
    @DisplayName("Active Session Count")
    class ActiveSessionCountTests {

        @Test
        @DisplayName("Should return correct active session count")
        void getActiveSessionCount_ShouldReturnCount() {
            SetOperations<String, Object> setOps = mock(SetOperations.class);
            when(redisTemplate.opsForSet()).thenReturn(setOps);
            when(setOps.size("user:sessions:" + userId)).thenReturn(3L);

            assertThat(tokenService.getActiveSessionCount(userId)).isEqualTo(3);
        }

        @Test
        @DisplayName("Should return 0 when no sessions")
        void getActiveSessionCount_WhenNoSessions_ShouldReturnZero() {
            SetOperations<String, Object> setOps = mock(SetOperations.class);
            when(redisTemplate.opsForSet()).thenReturn(setOps);
            when(setOps.size("user:sessions:" + userId)).thenReturn(null);

            assertThat(tokenService.getActiveSessionCount(userId)).isEqualTo(0);
        }
    }
}
