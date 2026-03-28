package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.dto.response.LoginHistoryResponse;
import com.minh.ticket_booking.auth.entity.LoginAttempt;
import com.minh.ticket_booking.auth.exception.AccountLockedException;
import com.minh.ticket_booking.auth.exception.RateLimitExceededException;
import com.minh.ticket_booking.auth.repository.LoginAttemptRepository;
import com.minh.ticket_booking.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    private static final String FAILED_ATTEMPTS_PREFIX = "login:failed:";
    private static final String ACCOUNT_LOCK_PREFIX = "login:locked:";
    private static final String IP_RATE_LIMIT_PREFIX = "login:ip:";

    private final RedisTemplate<String, Object> redisTemplate;
    private final LoginAttemptRepository loginAttemptRepository;
    private final UserRepository userRepository;
    private final SecurityProperties securityProperties;

    public void checkBruteForce(String email, String ipAddress) {
        if (isAccountLocked(email)) {
            long remainingMinutes = getAccountLockRemainingMinutes(email);
            throw new AccountLockedException(remainingMinutes);
        }
        if (isIpRateLimited(ipAddress)) {
            long retryAfter = getIpRateLimitRetryAfter(ipAddress);
            throw new RateLimitExceededException(retryAfter);
        }
    }

    @Transactional
    public void recordFailedLogin(String email, String ipAddress) {
        String failedKey = FAILED_ATTEMPTS_PREFIX + email;
        Long attempts = redisTemplate.opsForValue().increment(failedKey);
        if (attempts == 1) redisTemplate.expire(failedKey, Duration.ofMinutes(15));

        int maxAttempts = securityProperties.getMaxLoginAttempts();
        if (attempts != null && attempts >= maxAttempts) lockAccount(email);

        String ipKey = IP_RATE_LIMIT_PREFIX + ipAddress;
        Long ipAttempts = redisTemplate.opsForValue().increment(ipKey);
        if (ipAttempts == 1) redisTemplate.expire(ipKey, Duration.ofMinutes(1));

        LoginAttempt attempt = LoginAttempt.builder()
                .email(email).ipAddress(ipAddress)
                .success(false).attemptTime(Instant.now())
                .failureReason("Invalid credentials").build();
        loginAttemptRepository.save(attempt);
    }

    @Transactional
    public void recordSuccessfulLogin(String email, String ipAddress) {
        redisTemplate.delete(FAILED_ATTEMPTS_PREFIX + email);

        LoginAttempt attempt = LoginAttempt.builder()
                .email(email).ipAddress(ipAddress)
                .success(true).attemptTime(Instant.now()).build();
        loginAttemptRepository.save(attempt);
    }

    private void lockAccount(String email) {
        int lockDuration = securityProperties.getAccountLockDurationMinutes();
        String lockKey = ACCOUNT_LOCK_PREFIX + email;

        redisTemplate.opsForValue().set(lockKey, Instant.now().toString(),
                lockDuration, TimeUnit.MINUTES);

        userRepository.findByEmail(email).ifPresent(user -> {
            user.setAccountLocked(true);
            user.setLockoutEndTime(Instant.now().plus(lockDuration, ChronoUnit.MINUTES));
            userRepository.save(user);
        });
    }

    public boolean isAccountLocked(String email) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(ACCOUNT_LOCK_PREFIX + email));
    }

    public long getAccountLockRemainingMinutes(String email) {
        Long ttl = redisTemplate.getExpire(ACCOUNT_LOCK_PREFIX + email, TimeUnit.MINUTES);
        return ttl != null && ttl > 0 ? ttl : 0;
    }

    @Transactional
    public void unlockAccount(String email) {
        redisTemplate.delete(ACCOUNT_LOCK_PREFIX + email);
        redisTemplate.delete(FAILED_ATTEMPTS_PREFIX + email);
        userRepository.findByEmail(email).ifPresent(user -> {
            user.setAccountLocked(false);
            user.setLockoutEndTime(null);
            userRepository.save(user);
        });
    }

    public boolean isIpRateLimited(String ipAddress) {
        Object attempts = redisTemplate.opsForValue().get(IP_RATE_LIMIT_PREFIX + ipAddress);
        if (attempts == null) return false;
        return Integer.parseInt(attempts.toString()) >= securityProperties.getMaxLoginAttemptsPerIp();
    }

    public long getIpRateLimitRetryAfter(String ipAddress) {
        Long ttl = redisTemplate.getExpire(IP_RATE_LIMIT_PREFIX + ipAddress, TimeUnit.SECONDS);
        return ttl != null && ttl > 0 ? ttl : 60;
    }

    public int getFailedAttemptCount(String email) {
        Object attempts = redisTemplate.opsForValue().get(FAILED_ATTEMPTS_PREFIX + email);
        return attempts == null ? 0 : Integer.parseInt(attempts.toString());
    }

    public Page<LoginHistoryResponse> getLoginHistory(UUID userId, Instant since, Pageable pageable) {
        List<LoginAttempt> attempts = loginAttemptRepository.findRecentAttemptsByUserId(userId, since);

        List<LoginHistoryResponse> responses = attempts.stream()
                .map(attempt -> LoginHistoryResponse.builder()
                        .id(attempt.getId().toString())
                        .ipAddress(attempt.getIpAddress())
                        .deviceInfo(attempt.getDeviceInfo())
                        .success(attempt.isSuccess())
                        .failureReason(attempt.getFailureReason())
                        .attemptedAt(attempt.getAttemptedAt())
                        .build())
                .toList();

        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), responses.size());
        if (start >= responses.size()) return new PageImpl<>(List.of(), pageable, responses.size());
        return new PageImpl<>(responses.subList(start, end), pageable, responses.size());
    }
}
