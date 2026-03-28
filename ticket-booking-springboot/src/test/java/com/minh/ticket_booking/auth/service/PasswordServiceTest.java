package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.dto.request.ChangePasswordRequest;
import com.minh.ticket_booking.auth.dto.request.ForgotPasswordRequest;
import com.minh.ticket_booking.auth.dto.request.ResetPasswordRequest;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.entity.VerificationToken;
import com.minh.ticket_booking.auth.exception.InvalidTokenException;
import com.minh.ticket_booking.auth.exception.PasswordValidationException;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.repository.PasswordHistoryRepository;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.minh.ticket_booking.auth.repository.VerificationTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("PasswordService Unit Tests")
class PasswordServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordHistoryRepository passwordHistoryRepository;
    @Mock private VerificationTokenRepository verificationTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private TokenService tokenService;
    @Mock private EmailService emailService;
    @Mock private AuditLogService auditLogService;
    @Mock private SecurityProperties securityProperties;

    @InjectMocks
    private PasswordService passwordService;

    private UUID userId;
    private User testUser;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        testUser = User.builder()
                .id(userId)
                .email("test@example.com")
                .passwordHash("encoded-old-password")
                .firstName("Test")
                .lastName("User")
                .enabled(true)
                .emailVerified(true)
                .build();
    }

    // ==================== VALIDATE PASSWORD ====================
    @Nested
    @DisplayName("Validate Password")
    class ValidatePasswordTests {

        @BeforeEach
        void setUp() {
            SecurityProperties.Password passwordProps = new SecurityProperties.Password();
            passwordProps.setMinLength(12);
            passwordProps.setRequireUppercase(true);
            passwordProps.setRequireLowercase(true);
            passwordProps.setRequireDigit(true);
            passwordProps.setRequireSpecial(true);
            when(securityProperties.getPassword()).thenReturn(passwordProps);
        }

        @Test
        @DisplayName("Should return empty list for valid password")
        void validatePassword_WithStrongPassword_ShouldReturnEmpty() {
            List<String> violations = passwordService.validatePassword("StrongP@ssw123");
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("Should return violations for short password")
        void validatePassword_WithShortPassword_ShouldReturnViolations() {
            List<String> violations = passwordService.validatePassword("Sh@rt1");
            assertThat(violations).isNotEmpty();
            assertThat(violations.stream().anyMatch(v -> v.toLowerCase().contains("length")
                    || v.toLowerCase().contains("character"))).isTrue();
        }

        @Test
        @DisplayName("Should return violations for password without uppercase")
        void validatePassword_WithoutUppercase_ShouldReturnViolations() {
            List<String> violations = passwordService.validatePassword("nouppercase@123");
            assertThat(violations).isNotEmpty();
        }

        @Test
        @DisplayName("Should return violations for password without special chars")
        void validatePassword_WithoutSpecialChars_ShouldReturnViolations() {
            List<String> violations = passwordService.validatePassword("NoSpecialChar123");
            assertThat(violations).isNotEmpty();
        }
    }

    // ==================== CHANGE PASSWORD ====================
    @Nested
    @DisplayName("Change Password")
    class ChangePasswordTests {

        @BeforeEach
        void setUp() {
            SecurityProperties.Password passwordProps = new SecurityProperties.Password();
            passwordProps.setMinLength(12);
            passwordProps.setHistoryCount(5);
            passwordProps.setRequireUppercase(true);
            passwordProps.setRequireLowercase(true);
            passwordProps.setRequireDigit(true);
            passwordProps.setRequireSpecial(true);
            lenient().when(securityProperties.getPassword()).thenReturn(passwordProps);
            lenient().when(securityProperties.getPasswordHistoryCount()).thenReturn(5);
        }

        @Test
        @DisplayName("Should throw when current password is wrong")
        void changePassword_WrongCurrentPassword_ShouldThrow() {
            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .currentPassword("wrong-pass")
                    .newPassword("NewStrongP@ss1")
                    .confirmPassword("NewStrongP@ss1")
                    .build();

            when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
            when(passwordEncoder.matches("wrong-pass", "encoded-old-password")).thenReturn(false);

            assertThatThrownBy(() -> passwordService.changePassword(userId, request, "device-1"))
                    .isInstanceOf(PasswordValidationException.class)
                    .hasMessageContaining("incorrect");
        }

        @Test
        @DisplayName("Should throw when new password and confirm don't match")
        void changePassword_PasswordMismatch_ShouldThrow() {
            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .currentPassword("CurrentP@ss123")
                    .newPassword("NewStrongP@ss1")
                    .confirmPassword("DifferentP@ss1")
                    .build();

            when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
            when(passwordEncoder.matches("CurrentP@ss123", "encoded-old-password")).thenReturn(true);

            assertThatThrownBy(() -> passwordService.changePassword(userId, request, "device-1"))
                    .isInstanceOf(PasswordValidationException.class)
                    .hasMessageContaining("match");
        }

        @Test
        @DisplayName("Should throw when new password is same as current")
        void changePassword_SameAsCurrentPassword_ShouldThrow() {
            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .currentPassword("CurrentP@ss123")
                    .newPassword("CurrentP@ss123")
                    .confirmPassword("CurrentP@ss123")
                    .build();

            when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
            when(passwordEncoder.matches("CurrentP@ss123", "encoded-old-password")).thenReturn(true);
            when(passwordHistoryRepository.findRecentPasswords(eq(userId), anyInt()))
                    .thenReturn(List.of());

            assertThatThrownBy(() -> passwordService.changePassword(userId, request, "device-1"))
                    .isInstanceOf(PasswordValidationException.class);
        }

        @Test
        @DisplayName("Should revoke all sessions when logoutAllDevices is true")
        void changePassword_WithLogoutAll_ShouldRevokeAllSessions() {
            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .currentPassword("CurrentP@ss123")
                    .newPassword("NewStrongP@ss1")
                    .confirmPassword("NewStrongP@ss1")
                    .logoutAllDevices(true)
                    .build();

            when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
            when(passwordEncoder.matches("CurrentP@ss123", "encoded-old-password")).thenReturn(true);
            when(passwordEncoder.matches("NewStrongP@ss1", "encoded-old-password")).thenReturn(false);
            when(passwordEncoder.encode("NewStrongP@ss1")).thenReturn("encoded-new-password");
            when(passwordHistoryRepository.findRecentPasswords(eq(userId), anyInt()))
                    .thenReturn(List.of());

            passwordService.changePassword(userId, request, "device-1");

            verify(tokenService).revokeAllSessions(userId);
            verify(emailService).sendPasswordChangedEmail("test@example.com", "Test");
        }

        @Test
        @DisplayName("Should revoke other sessions when logoutAllDevices is false")
        void changePassword_WithoutLogoutAll_ShouldRevokeOtherSessions() {
            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .currentPassword("CurrentP@ss123")
                    .newPassword("NewStrongP@ss1")
                    .confirmPassword("NewStrongP@ss1")
                    .logoutAllDevices(false)
                    .build();

            when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
            when(passwordEncoder.matches("CurrentP@ss123", "encoded-old-password")).thenReturn(true);
            when(passwordEncoder.matches("NewStrongP@ss1", "encoded-old-password")).thenReturn(false);
            when(passwordEncoder.encode("NewStrongP@ss1")).thenReturn("encoded-new-password");
            when(passwordHistoryRepository.findRecentPasswords(eq(userId), anyInt()))
                    .thenReturn(List.of());

            passwordService.changePassword(userId, request, "device-1");

            verify(tokenService).revokeOtherSessions(userId, "device-1");
            verify(tokenService, never()).revokeAllSessions(userId);
        }
    }

    // ==================== FORGOT PASSWORD ====================
    @Nested
    @DisplayName("Forgot Password")
    class ForgotPasswordTests {

        @Test
        @DisplayName("Should send reset email when user exists")
        void forgotPassword_WhenUserExists_ShouldSendEmail() {
            ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                    .email("test@example.com").build();

            when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(testUser));
            when(verificationTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            passwordService.forgotPassword(request);

            verify(emailService).sendPasswordResetEmail(eq("test@example.com"), eq("Test"), anyString());
        }

        @Test
        @DisplayName("Should not throw when user doesn't exist (security: no info leak)")
        void forgotPassword_WhenUserNotExists_ShouldNotThrow() {
            ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                    .email("nonexistent@example.com").build();

            when(userRepository.findByEmail("nonexistent@example.com")).thenReturn(Optional.empty());

            // Should not throw
            passwordService.forgotPassword(request);

            verify(emailService, never()).sendPasswordResetEmail(anyString(), anyString(), anyString());
        }
    }

    // ==================== RESET PASSWORD ====================
    @Nested
    @DisplayName("Reset Password")
    class ResetPasswordTests {

        @BeforeEach
        void setUp() {
            SecurityProperties.Password passwordProps = new SecurityProperties.Password();
            passwordProps.setMinLength(12);
            passwordProps.setHistoryCount(5);
            passwordProps.setRequireUppercase(true);
            passwordProps.setRequireLowercase(true);
            passwordProps.setRequireDigit(true);
            passwordProps.setRequireSpecial(true);
            lenient().when(securityProperties.getPassword()).thenReturn(passwordProps);
            lenient().when(securityProperties.getPasswordHistoryCount()).thenReturn(5);
        }

        @Test
        @DisplayName("Should throw InvalidTokenException for non-existent token")
        void resetPassword_WithInvalidToken_ShouldThrow() {
            ResetPasswordRequest request = ResetPasswordRequest.builder()
                    .token("bad-token")
                    .newPassword("NewP@ssword123")
                    .confirmPassword("NewP@ssword123")
                    .build();

            when(verificationTokenRepository.findByTokenAndTokenType(anyString(), any()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> passwordService.resetPassword(request))
                    .isInstanceOf(InvalidTokenException.class);
        }

        @Test
        @DisplayName("Should throw when passwords don't match in reset")
        void resetPassword_PasswordMismatch_ShouldThrow() {
            ResetPasswordRequest request = ResetPasswordRequest.builder()
                    .token("valid-token")
                    .newPassword("NewP@ssword123")
                    .confirmPassword("DifferentP@ss1")
                    .build();

            // Password mismatch is checked BEFORE token lookup, so no stubs needed

            assertThatThrownBy(() -> passwordService.resetPassword(request))
                    .isInstanceOf(PasswordValidationException.class);
        }
    }
}
