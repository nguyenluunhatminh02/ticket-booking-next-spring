package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.dto.request.*;
import com.minh.ticket_booking.auth.dto.response.AuthResponse;
import com.minh.ticket_booking.auth.entity.*;
import com.minh.ticket_booking.auth.entity.enums.TokenType;
import com.minh.ticket_booking.auth.exception.*;
import com.minh.ticket_booking.auth.repository.*;
import com.minh.ticket_booking.auth.security.JwtTokenProvider;
import com.minh.ticket_booking.booking.event.EventProducer;
import com.minh.ticket_booking.booking.event.KafkaEvents;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthenticationService {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenService tokenService;
    private final DeviceService deviceService;
    private final PasswordService passwordService;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final PasswordHistoryRepository passwordHistoryRepository;
    private final SecurityProperties securityProperties;
    private final LoginAttemptService loginAttemptService;
    private final MfaService mfaService;
    private final AuditLogService auditLogService;
    private final EmailService emailService;
    private final RedisTemplate<String, String> stringRedisTemplate;
    private final EventProducer eventProducer;

    @org.springframework.beans.factory.annotation.Value("${app.skip-email-verification:false}")
    private boolean skipEmailVerification;

    // ==================== LOGIN ====================
    @Transactional
    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        String email = request.getEmail().toLowerCase();
        String ipAddress = getClientIpAddress(httpRequest);

        // Step 1: Check brute force
        loginAttemptService.checkBruteForce(email, ipAddress);

        try {
            // Step 2: Authenticate
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword()));

            SecurityContextHolder.getContext().setAuthentication(authentication);
            UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();

            // Step 3: Check email verified
            if (!userPrincipal.isEmailVerified()) {
                throw new EmailNotVerifiedException(email);
            }

            // Step 4: Check account locked
            if (!userPrincipal.isAccountNonLocked()) {
                throw new AccountLockedException();
            }

            // Step 5: Record successful login
            loginAttemptService.recordSuccessfulLogin(email, ipAddress);

            // Step 6: Check MFA
            if (userPrincipal.isMfaEnabled()) {
                String deviceId = request.getDeviceId();
                if (deviceId != null && deviceService.isDeviceTrusted(userPrincipal.getId(), deviceId)) {
                    return createAuthResponse(userPrincipal, request, httpRequest);
                }

                String mfaToken = jwtTokenProvider.generateMfaToken(userPrincipal.getId());
                auditLogService.log(userPrincipal.getId(), "MFA_REQUIRED",
                        "MFA verification required for login", ipAddress);
                return AuthResponse.mfaRequired(mfaToken);
            }

            // Step 7: Create tokens & response
            return createAuthResponse(userPrincipal, request, httpRequest);

        } catch (org.springframework.security.authentication.BadCredentialsException e) {
            loginAttemptService.recordFailedLogin(email, ipAddress);
            throw new BadCredentialsException();
        } catch (org.springframework.security.authentication.LockedException e) {
            throw new AccountLockedException();
        } catch (org.springframework.security.authentication.DisabledException e) {
            // Check if disabled because email not verified vs actually disabled
            userRepository.findByEmail(email).ifPresent(user -> {
                if (!user.isEmailVerified()) {
                    throw new EmailNotVerifiedException(email);
                }
            });
            throw new AuthException("Account is disabled", org.springframework.http.HttpStatus.FORBIDDEN);
        }
    }

    // ==================== VERIFY MFA ====================
    @Transactional
    public AuthResponse verifyMfa(MfaVerifyRequest request, HttpServletRequest httpRequest) {
        if (!jwtTokenProvider.validateToken(request.getMfaToken())) {
            throw new InvalidTokenException("MFA", "invalid or expired");
        }

        String tokenType = jwtTokenProvider.getTokenType(request.getMfaToken());
        if (!"MFA_PENDING".equals(tokenType)) {
            throw new InvalidTokenException("Invalid MFA token");
        }

        UUID userId = jwtTokenProvider.getUserIdFromToken(request.getMfaToken());
        User user = userRepository.findByIdWithRolesAndPermissions(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        if (!mfaService.verifyTotp(userId, request.getTotpCode())) {
            String ipAddress = getClientIpAddress(httpRequest);
            auditLogService.log(userId, "MFA_FAILED", "Invalid TOTP code", ipAddress);
            throw MfaException.invalidCode();
        }

        UserPrincipal userPrincipal = UserPrincipal.create(user);

        LoginRequest loginRequest = LoginRequest.builder()
                .deviceId(request.getDeviceId())
                .deviceName(request.getDeviceName())
                .deviceType(request.getDeviceType())
                .build();

        return createAuthResponse(userPrincipal, loginRequest, httpRequest);
    }

    // ==================== REGISTER ====================
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.getEmail().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new ResourceAlreadyExistsException("User", "email", email);
        }

        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw PasswordValidationException.passwordMismatch();
        }

        List<String> violations = passwordService.validatePassword(request.getPassword());
        if (!violations.isEmpty()) {
            throw new PasswordValidationException(
                    "Password does not meet security requirements",
                    violations.toArray(new String[0]));
        }

        Role userRole = roleRepository.findByName("USER")
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", "USER"));

        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .phoneNumber(request.getPhoneNumber())
                .roles(new HashSet<>(Set.of(userRole)))
                .enabled(true)
                .emailVerified(skipEmailVerification)
                .accountLocked(false)
                .mfaEnabled(false)
                .build();

        user = userRepository.save(user);
        savePasswordToHistory(user.getId(), request.getPassword());

        // Publish user registered event to Kafka
        eventProducer.publishUserRegistered(KafkaEvents.UserRegisteredEvent.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .build());

        String verificationToken = UUID.randomUUID().toString();
        VerificationToken token = VerificationToken.builder()
                .token(verificationToken)
                .tokenType(TokenType.EMAIL_VERIFICATION)
                .userId(user.getId())
                .expiresAt(Instant.now().plus(24, ChronoUnit.HOURS))
                .used(false)
                .build();
        verificationTokenRepository.save(token);

        emailService.sendVerificationEmail(email, user.getFirstName(), verificationToken);

        log.info("User registered: {}", email);
        auditLogService.log(user.getId(), "USER_REGISTERED",
                "User registered, awaiting email verification", null);

        return AuthResponse.builder()
                .mfaRequired(false)
                .user(AuthResponse.UserInfo.builder()
                        .id(user.getId().toString())
                        .email(user.getEmail())
                        .firstName(user.getFirstName())
                        .lastName(user.getLastName())
                        .build())
                .build();
    }

    // ==================== REFRESH TOKEN ====================
    @Transactional
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        String refreshToken = request.getRefreshToken();

        if (!jwtTokenProvider.validateRefreshToken(refreshToken)) {
            throw new InvalidTokenException("Refresh", "invalid or expired");
        }

        if (tokenService.isTokenBlacklisted(refreshToken)) {
            throw new InvalidTokenException("Refresh token has been revoked");
        }

        UUID userId = jwtTokenProvider.getUserIdFromToken(refreshToken);
        String deviceId = jwtTokenProvider.getDeviceIdFromToken(refreshToken);

        if (!tokenService.validateRefreshToken(userId, deviceId, refreshToken)) {
            throw new InvalidTokenException("Invalid refresh token");
        }

        User user = userRepository.findByIdWithRolesAndPermissions(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        if (!user.isEnabled() || user.isAccountLocked()) {
            throw new AuthException("Account is disabled or locked",
                    org.springframework.http.HttpStatus.FORBIDDEN);
        }

        UserPrincipal userPrincipal = UserPrincipal.create(user);
        String newRefreshToken = tokenService.rotateRefreshToken(userPrincipal, deviceId, refreshToken);
        String newAccessToken = jwtTokenProvider.generateAccessToken(userPrincipal, deviceId);

        log.debug("Refreshed tokens for user {} on device {}", userId, deviceId);

        return AuthResponse.of(
                newAccessToken, newRefreshToken,
                jwtTokenProvider.getAccessTokenExpirationMs() / 1000,
                mapToUserInfo(userPrincipal));
    }

    // ==================== LOGOUT ====================
    @Transactional
    public void logout(String accessToken, String deviceId) {
        UUID userId = jwtTokenProvider.getUserIdFromToken(accessToken);
        tokenService.blacklistToken(accessToken);
        tokenService.revokeDeviceSession(userId, deviceId);
        SecurityContextHolder.clearContext();
        auditLogService.log(userId, "LOGOUT", "User logged out", null);
        log.info("User {} logged out from device {}", userId, deviceId);
    }

    @Transactional
    @CacheEvict(value = {"userDetails", "userDetailsById"}, allEntries = true)
    public void logoutAllDevices(UUID userId, String accessToken) {
        tokenService.blacklistToken(accessToken);
        tokenService.revokeAllSessions(userId);
        SecurityContextHolder.clearContext();
        auditLogService.log(userId, "LOGOUT_ALL", "User logged out from all devices", null);
        log.info("User {} logged out from all devices", userId);
    }

    // ==================== VERIFY EMAIL ====================
    @Transactional
    public void verifyEmail(String token) {
        VerificationToken verificationToken = verificationTokenRepository
                .findByTokenAndTokenType(token, TokenType.EMAIL_VERIFICATION)
                .orElseThrow(() -> new InvalidTokenException("Verification token not found"));

        if (verificationToken.isUsed()) throw new InvalidTokenException("Verification token already used");
        if (verificationToken.isExpired()) throw new InvalidTokenException("Verification token has expired");

        User user = userRepository.findById(verificationToken.getUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", verificationToken.getUser().getId()));

        user.setEmailVerified(true);
        userRepository.save(user);

        verificationToken.setUsed(true);
        verificationTokenRepository.save(verificationToken);

        auditLogService.log(user.getId(), "EMAIL_VERIFIED", "Email address verified", null);
        log.info("Email verified for user: {}", user.getEmail());
    }

    // ==================== RESEND VERIFICATION ====================
    @Transactional
    public void resendVerificationEmail(ResendVerificationRequest request) {
        String email = request.getEmail().toLowerCase();

        userRepository.findByEmail(email).ifPresent(user -> {
            if (user.isEmailVerified()) return;

            String throttleKey = "verification:resend:" + email;
            if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(throttleKey))) {
                throw new RateLimitExceededException(60);
            }

            verificationTokenRepository.invalidateTokensByUserIdAndType(
                    user.getId(), TokenType.EMAIL_VERIFICATION);

            String verificationToken = UUID.randomUUID().toString();
            VerificationToken token = VerificationToken.builder()
                    .token(verificationToken)
                    .tokenType(TokenType.EMAIL_VERIFICATION)
                    .userId(user.getId())
                    .expiresAt(Instant.now().plus(24, ChronoUnit.HOURS))
                    .used(false)
                    .build();
            verificationTokenRepository.save(token);

            emailService.sendVerificationEmail(email, user.getFirstName(), verificationToken);
            stringRedisTemplate.opsForValue().set(throttleKey, "1", 60, TimeUnit.SECONDS);

            auditLogService.log(user.getId(), "VERIFICATION_EMAIL_RESENT",
                    "Verification email resent", null);
        });
    }

    // ==================== DEACTIVATE ACCOUNT ====================
    @Transactional
    @CacheEvict(value = {"userDetails", "userDetailsById"}, allEntries = true)
    public void deactivateAccount(UUID userId, DeactivateAccountRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BadCredentialsException("Invalid password");
        }

        user.setEnabled(false);
        userRepository.save(user);
        tokenService.revokeAllSessions(userId);
        SecurityContextHolder.clearContext();

        String reason = request.getReason() != null ? request.getReason() : "User requested";
        auditLogService.log(userId, "ACCOUNT_DEACTIVATED", "Account deactivated: " + reason, null);
    }

    // ==================== UPDATE PROFILE ====================
    @Transactional
    @CacheEvict(value = {"userDetails", "userDetailsById"}, allEntries = true)
    public User updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        if (request.getFirstName() != null) user.setFirstName(request.getFirstName());
        if (request.getLastName() != null) user.setLastName(request.getLastName());
        if (request.getPhoneNumber() != null) user.setPhoneNumber(request.getPhoneNumber());
        if (request.getUsername() != null) {
            if (userRepository.existsByUsername(request.getUsername())
                    && !request.getUsername().equals(user.getUsername())) {
                throw new ResourceAlreadyExistsException("User", "username", request.getUsername());
            }
            user.setUsername(request.getUsername());
        }

        user = userRepository.save(user);
        auditLogService.log(userId, "PROFILE_UPDATED", "Profile information updated", null);
        return user;
    }

    // ==================== PRIVATE HELPERS ====================
    private AuthResponse createAuthResponse(UserPrincipal userPrincipal, LoginRequest request,
                                             HttpServletRequest httpRequest) {
        if (!tokenService.canCreateNewSession(userPrincipal.getId())) {
            String deviceId = request.getDeviceId();
            if (deviceId == null || !tokenService.getActiveDeviceIds(userPrincipal.getId()).contains(deviceId)) {
                throw new DeviceLimitExceededException(securityProperties.getMaxDevicesPerUser());
            }
        }

        UserDevice device = deviceService.registerDevice(
                userPrincipal.getId(), request.getDeviceId(),
                request.getDeviceName(), request.getDeviceType(), httpRequest);

        String deviceId = device.getDeviceId();
        String accessToken = jwtTokenProvider.generateAccessToken(userPrincipal, deviceId);
        String refreshToken = jwtTokenProvider.generateRefreshToken(userPrincipal, deviceId, Boolean.TRUE.equals(request.getRememberMe()));

        tokenService.storeRefreshToken(userPrincipal.getId(), deviceId, refreshToken);
        userRepository.updateLastLoginAt(userPrincipal.getId(), Instant.now());

        String ipAddress = getClientIpAddress(httpRequest);
        auditLogService.log(userPrincipal.getId(), "LOGIN_SUCCESS",
                "User logged in from device: " + device.getDeviceName(), ipAddress);

        return AuthResponse.of(accessToken, refreshToken,
                jwtTokenProvider.getAccessTokenExpirationMs() / 1000,
                mapToUserInfo(userPrincipal));
    }

    private void savePasswordToHistory(UUID userId, String rawPassword) {
        PasswordHistory history = PasswordHistory.builder()
                .userId(userId).passwordHash(passwordEncoder.encode(rawPassword)).build();
        passwordHistoryRepository.save(history);
        passwordHistoryRepository.deleteOldPasswords(userId, securityProperties.getPasswordHistoryCount());
    }

    private AuthResponse.UserInfo mapToUserInfo(UserPrincipal userPrincipal) {
        return AuthResponse.UserInfo.builder()
                .id(userPrincipal.getId().toString())
                .email(userPrincipal.getEmail())
                .firstName(userPrincipal.getFirstName())
                .lastName(userPrincipal.getLastName())
                .roles(userPrincipal.getRoleNames())
                .mfaEnabled(userPrincipal.isMfaEnabled())
                .build();
    }

    private String getClientIpAddress(HttpServletRequest request) {
        String[] headerNames = {"X-Forwarded-For", "Proxy-Client-IP", "WL-Proxy-Client-IP"};
        for (String header : headerNames) {
            String ip = request.getHeader(header);
            if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
                if (ip.contains(",")) ip = ip.split(",")[0].trim();
                return ip;
            }
        }
        return request.getRemoteAddr();
    }
}
