package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.dto.request.ChangePasswordRequest;
import com.minh.ticket_booking.auth.dto.request.ForgotPasswordRequest;
import com.minh.ticket_booking.auth.dto.request.ResetPasswordRequest;
import com.minh.ticket_booking.auth.entity.PasswordHistory;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.entity.VerificationToken;
import com.minh.ticket_booking.auth.entity.enums.TokenType;
import com.minh.ticket_booking.auth.exception.InvalidTokenException;
import com.minh.ticket_booking.auth.exception.PasswordValidationException;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.repository.PasswordHistoryRepository;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.minh.ticket_booking.auth.repository.VerificationTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.passay.*;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordService {

    private final UserRepository userRepository;
    private final PasswordHistoryRepository passwordHistoryRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final EmailService emailService;
    private final AuditLogService auditLogService;
    private final SecurityProperties securityProperties;

    public List<String> validatePassword(String password) {
        SecurityProperties.Password config = securityProperties.getPassword();

        PasswordValidator validator = new PasswordValidator(Arrays.asList(
                new LengthRule(config.getMinLength(), config.getMaxLength()),
                new CharacterRule(EnglishCharacterData.UpperCase, 1),
                new CharacterRule(EnglishCharacterData.LowerCase, 1),
                new CharacterRule(EnglishCharacterData.Digit, 1),
                new CharacterRule(EnglishCharacterData.Special, 1),
                new WhitespaceRule(),
                new IllegalSequenceRule(EnglishSequenceData.Alphabetical, 6, false),
                new IllegalSequenceRule(EnglishSequenceData.Numerical, 6, false),
                new IllegalSequenceRule(EnglishSequenceData.USQwerty, 6, false)
        ));

        RuleResult result = validator.validate(new PasswordData(password));
        if (result.isValid()) return List.of();
        List<String> messages = validator.getMessages(result);
        log.warn("Password validation failed — violations: {}", messages);
        return messages;
    }

    public boolean isPasswordReused(UUID userId, String rawPassword) {
        List<PasswordHistory> history = passwordHistoryRepository
                .findRecentPasswords(userId, securityProperties.getPasswordHistoryCount());

        for (PasswordHistory ph : history) {
            if (passwordEncoder.matches(rawPassword, ph.getPasswordHash())) return true;
        }
        return false;
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String email = request.getEmail().toLowerCase();

        userRepository.findByEmail(email).ifPresent(user -> {
            String resetToken = UUID.randomUUID().toString();

            verificationTokenRepository.invalidateTokensByUserIdAndType(
                    user.getId(), TokenType.PASSWORD_RESET);

            VerificationToken token = VerificationToken.builder()
                    .token(resetToken)
                    .tokenType(TokenType.PASSWORD_RESET)
                    .userId(user.getId())
                    .expiresAt(Instant.now().plus(30, ChronoUnit.MINUTES))
                    .used(false)
                    .build();
            verificationTokenRepository.save(token);

            emailService.sendPasswordResetEmail(email, user.getFirstName(), resetToken);
            auditLogService.log(user.getId(), "PASSWORD_RESET_REQUESTED",
                    "Password reset email sent", null);
        });
    }

    @Transactional
    @CacheEvict(value = {"userDetails", "userDetailsById"}, allEntries = true)
    public void resetPassword(ResetPasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw PasswordValidationException.passwordMismatch();
        }

        List<String> violations = validatePassword(request.getNewPassword());
        if (!violations.isEmpty()) {
            throw new PasswordValidationException(
                    "Password does not meet security requirements",
                    violations.toArray(new String[0]));
        }

        VerificationToken token = verificationTokenRepository
                .findByTokenAndTokenType(request.getToken(), TokenType.PASSWORD_RESET)
                .orElseThrow(() -> new InvalidTokenException("Invalid reset token"));

        if (token.isUsed()) throw new InvalidTokenException("Reset token has already been used");
        if (token.isExpired()) throw new InvalidTokenException("Reset token has expired");

        User user = userRepository.findById(token.getUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", token.getUser().getId()));

        if (isPasswordReused(user.getId(), request.getNewPassword())) {
            throw PasswordValidationException.passwordReused();
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        savePasswordToHistory(user.getId(), request.getNewPassword());

        token.setUsed(true);
        verificationTokenRepository.save(token);

        tokenService.revokeAllSessions(user.getId());
        emailService.sendPasswordChangedEmail(user.getEmail(), user.getFirstName());
        auditLogService.log(user.getId(), "PASSWORD_RESET", "Password reset successfully", null);
    }

    @Transactional
    @CacheEvict(value = {"userDetails", "userDetailsById"}, allEntries = true)
    public void changePassword(UUID userId, ChangePasswordRequest request, String currentDeviceId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw PasswordValidationException.incorrectCurrentPassword();
        }

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw PasswordValidationException.passwordMismatch();
        }

        List<String> violations = validatePassword(request.getNewPassword());
        if (!violations.isEmpty()) {
            throw new PasswordValidationException(
                    "Password does not meet security requirements",
                    violations.toArray(new String[0]));
        }

        if (isPasswordReused(userId, request.getNewPassword())) {
            throw PasswordValidationException.passwordReused();
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new PasswordValidationException("New password cannot be the same as current password");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        savePasswordToHistory(userId, request.getNewPassword());

        if (Boolean.TRUE.equals(request.getLogoutAllDevices())) {
            tokenService.revokeAllSessions(userId);
        } else {
            tokenService.revokeOtherSessions(userId, currentDeviceId);
        }

        emailService.sendPasswordChangedEmail(user.getEmail(), user.getFirstName());
        auditLogService.log(userId, "PASSWORD_CHANGED", "Password changed successfully", null);
    }

    private void savePasswordToHistory(UUID userId, String rawPassword) {
        PasswordHistory history = PasswordHistory.builder()
                .userId(userId).passwordHash(passwordEncoder.encode(rawPassword)).build();
        passwordHistoryRepository.save(history);
        passwordHistoryRepository.deleteOldPasswords(userId, securityProperties.getPasswordHistoryCount());
    }
}
