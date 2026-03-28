package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.dto.request.LoginRequest;
import com.minh.ticket_booking.auth.dto.request.RegisterRequest;
import com.minh.ticket_booking.auth.dto.response.AuthResponse;
import com.minh.ticket_booking.auth.entity.Role;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.entity.UserDevice;
import com.minh.ticket_booking.auth.exception.*;
import com.minh.ticket_booking.auth.repository.*;
import com.minh.ticket_booking.auth.security.JwtTokenProvider;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthenticationService Unit Tests")
class AuthenticationServiceTest {

    @Mock private AuthenticationManager authenticationManager;
    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private TokenService tokenService;
    @Mock private DeviceService deviceService;
    @Mock private PasswordService passwordService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private VerificationTokenRepository verificationTokenRepository;
    @Mock private PasswordHistoryRepository passwordHistoryRepository;
    @Mock private SecurityProperties securityProperties;
    @Mock private LoginAttemptService loginAttemptService;
    @Mock private MfaService mfaService;
    @Mock private AuditLogService auditLogService;
    @Mock private EmailService emailService;
    @Mock private RedisTemplate<String, String> stringRedisTemplate;
    @Mock private HttpServletRequest httpServletRequest;
    @Mock private com.minh.ticket_booking.booking.event.EventProducer eventProducer;

    @InjectMocks
    private AuthenticationService authenticationService;

    private User testUser;
    private UserPrincipal testUserPrincipal;
    private UUID testUserId;

    @BeforeEach
    void setUp() {
        testUserId = UUID.randomUUID();
        Role userRole = Role.builder().id(UUID.randomUUID()).name("USER").build();

        testUser = User.builder()
                .id(testUserId)
                .email("test@example.com")
                .passwordHash("encoded-password")
                .firstName("Test")
                .lastName("User")
                .roles(new HashSet<>(Set.of(userRole)))
                .enabled(true)
                .emailVerified(true)
                .accountLocked(false)
                .mfaEnabled(false)
                .build();

        testUserPrincipal = UserPrincipal.create(testUser);
    }

    // ==================== LOGIN TESTS ====================
    @Nested
    @DisplayName("Login")
    class LoginTests {

        private LoginRequest validLoginRequest;

        @BeforeEach
        void setUp() {
            validLoginRequest = LoginRequest.builder()
                    .email("test@example.com")
                    .password("TestPassword@123")
                    .build();

            when(httpServletRequest.getHeader("X-Forwarded-For")).thenReturn(null);
            when(httpServletRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        }

        @Test
        @DisplayName("Should login successfully with valid credentials")
        void login_WithValidCredentials_ShouldReturnAuthResponse() {
            // Arrange
            Authentication auth = mock(Authentication.class);
            when(auth.getPrincipal()).thenReturn(testUserPrincipal);
            when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                    .thenReturn(auth);
            when(tokenService.canCreateNewSession(testUserId)).thenReturn(true);

            UserDevice mockDevice = UserDevice.builder()
                    .deviceId("test-device-id")
                    .deviceName("Test Device")
                    .deviceType("DESKTOP")
                    .build();
            when(deviceService.registerDevice(eq(testUserId), any(), any(), any(), any(HttpServletRequest.class)))
                    .thenReturn(mockDevice);

            when(jwtTokenProvider.generateAccessToken(any(UserPrincipal.class), anyString()))
                    .thenReturn("access-token");
            when(jwtTokenProvider.generateRefreshToken(any(UserPrincipal.class), anyString(), anyBoolean()))
                    .thenReturn("refresh-token");
            when(jwtTokenProvider.getAccessTokenExpirationMs()).thenReturn(900000L);

            // Act
            AuthResponse response = authenticationService.login(validLoginRequest, httpServletRequest);

            // Assert
            assertThat(response).isNotNull();
            assertThat(response.getAccessToken()).isEqualTo("access-token");
            assertThat(response.getRefreshToken()).isEqualTo("refresh-token");
            assertThat(response.isMfaRequired()).isFalse();

            verify(loginAttemptService).checkBruteForce("test@example.com", "127.0.0.1");
            verify(loginAttemptService).recordSuccessfulLogin("test@example.com", "127.0.0.1");
        }

        @Test
        @DisplayName("Should throw BadCredentialsException on wrong password")
        void login_WithWrongPassword_ShouldThrowBadCredentials() {
            when(authenticationManager.authenticate(any()))
                    .thenThrow(new org.springframework.security.authentication.BadCredentialsException("Bad creds"));

            assertThatThrownBy(() -> authenticationService.login(validLoginRequest, httpServletRequest))
                    .isInstanceOf(BadCredentialsException.class);

            verify(loginAttemptService).recordFailedLogin("test@example.com", "127.0.0.1");
        }

        @Test
        @DisplayName("Should throw EmailNotVerifiedException for unverified email")
        void login_WithUnverifiedEmail_ShouldThrowEmailNotVerified() {
            User unverifiedUser = User.builder()
                    .id(testUserId).email("test@example.com")
                    .passwordHash("pass").firstName("T").lastName("U")
                    .roles(new HashSet<>(Set.of(Role.builder().id(UUID.randomUUID()).name("USER").build())))
                    .enabled(true).emailVerified(false).accountLocked(false).mfaEnabled(false)
                    .build();
            UserPrincipal unverifiedPrincipal = UserPrincipal.create(unverifiedUser);

            Authentication auth = mock(Authentication.class);
            when(auth.getPrincipal()).thenReturn(unverifiedPrincipal);
            when(authenticationManager.authenticate(any())).thenReturn(auth);

            assertThatThrownBy(() -> authenticationService.login(validLoginRequest, httpServletRequest))
                    .isInstanceOf(EmailNotVerifiedException.class);
        }

        @Test
        @DisplayName("Should return MFA required response when MFA is enabled")
        void login_WithMfaEnabled_ShouldReturnMfaRequired() {
            User mfaUser = User.builder()
                    .id(testUserId).email("test@example.com")
                    .passwordHash("pass").firstName("T").lastName("U")
                    .roles(new HashSet<>(Set.of(Role.builder().id(UUID.randomUUID()).name("USER").build())))
                    .enabled(true).emailVerified(true).accountLocked(false).mfaEnabled(true)
                    .build();
            UserPrincipal mfaPrincipal = UserPrincipal.create(mfaUser);

            Authentication auth = mock(Authentication.class);
            when(auth.getPrincipal()).thenReturn(mfaPrincipal);
            when(authenticationManager.authenticate(any())).thenReturn(auth);
            // deviceId is null in request, so isDeviceTrusted is short-circuited (never called)
            when(jwtTokenProvider.generateMfaToken(testUserId)).thenReturn("mfa-token");

            AuthResponse response = authenticationService.login(validLoginRequest, httpServletRequest);

            assertThat(response.isMfaRequired()).isTrue();
            assertThat(response.getMfaToken()).isEqualTo("mfa-token");
            assertThat(response.getAccessToken()).isNull();
        }

        @Test
        @DisplayName("Should throw AccountLockedException for locked account")
        void login_WithLockedAccount_ShouldThrowAccountLocked() {
            User lockedUser = User.builder()
                    .id(testUserId).email("test@example.com")
                    .passwordHash("pass").firstName("T").lastName("U")
                    .roles(new HashSet<>(Set.of(Role.builder().id(UUID.randomUUID()).name("USER").build())))
                    .enabled(true).emailVerified(true).accountLocked(true).mfaEnabled(false)
                    .lockoutEndTime(java.time.Instant.now().plusSeconds(3600))
                    .build();
            UserPrincipal lockedPrincipal = UserPrincipal.create(lockedUser);

            Authentication auth = mock(Authentication.class);
            when(auth.getPrincipal()).thenReturn(lockedPrincipal);
            when(authenticationManager.authenticate(any())).thenReturn(auth);

            assertThatThrownBy(() -> authenticationService.login(validLoginRequest, httpServletRequest))
                    .isInstanceOf(AccountLockedException.class);
        }
    }

    // ==================== REGISTER TESTS ====================
    @Nested
    @DisplayName("Register")
    class RegisterTests {

        private RegisterRequest validRegisterRequest;

        @BeforeEach
        void setUp() {
            validRegisterRequest = RegisterRequest.builder()
                    .firstName("John")
                    .lastName("Doe")
                    .email("john@example.com")
                    .password("StrongPass@123")
                    .confirmPassword("StrongPass@123")
                    .build();
        }

        @Test
        @DisplayName("Should register user successfully")
        void register_WithValidData_ShouldSucceed() {
            Role userRole = Role.builder().id(UUID.randomUUID()).name("USER").build();
            when(userRepository.existsByEmail("john@example.com")).thenReturn(false);
            when(passwordService.validatePassword("StrongPass@123")).thenReturn(List.of());
            when(roleRepository.findByName("USER")).thenReturn(Optional.of(userRole));
            when(passwordEncoder.encode(anyString())).thenReturn("encoded");
            when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(UUID.randomUUID());
                return u;
            });
            when(verificationTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            AuthResponse response = authenticationService.register(validRegisterRequest);

            assertThat(response).isNotNull();
            verify(emailService).sendVerificationEmail(eq("john@example.com"), eq("John"), anyString());
            verify(userRepository).save(any(User.class));
        }

        @Test
        @DisplayName("Should throw ResourceAlreadyExistsException for duplicate email")
        void register_WithDuplicateEmail_ShouldThrow() {
            when(userRepository.existsByEmail("john@example.com")).thenReturn(true);

            assertThatThrownBy(() -> authenticationService.register(validRegisterRequest))
                    .isInstanceOf(ResourceAlreadyExistsException.class);

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should throw PasswordValidationException for password mismatch")
        void register_WithPasswordMismatch_ShouldThrow() {
            RegisterRequest mismatch = RegisterRequest.builder()
                    .firstName("John").lastName("Doe")
                    .email("john@example.com")
                    .password("StrongPass@123")
                    .confirmPassword("DifferentPass@1")
                    .build();

            when(userRepository.existsByEmail("john@example.com")).thenReturn(false);

            assertThatThrownBy(() -> authenticationService.register(mismatch))
                    .isInstanceOf(PasswordValidationException.class);
        }

        @Test
        @DisplayName("Should throw PasswordValidationException for weak password")
        void register_WithWeakPassword_ShouldThrow() {
            when(userRepository.existsByEmail("john@example.com")).thenReturn(false);
            when(passwordService.validatePassword("StrongPass@123"))
                    .thenReturn(List.of("Password is too short"));

            assertThatThrownBy(() -> authenticationService.register(validRegisterRequest))
                    .isInstanceOf(PasswordValidationException.class);
        }
    }

    // ==================== LOGOUT TESTS ====================
    @Nested
    @DisplayName("Logout")
    class LogoutTests {

        @Test
        @DisplayName("Should logout successfully and blacklist token")
        void logout_ShouldBlacklistTokenAndRevokeSession() {
            when(jwtTokenProvider.getUserIdFromToken("access-token")).thenReturn(testUserId);

            authenticationService.logout("access-token", "device-1");

            verify(tokenService).blacklistToken("access-token");
            verify(tokenService).revokeDeviceSession(testUserId, "device-1");
            verify(auditLogService).log(eq(testUserId), eq("LOGOUT"), anyString(), isNull());
        }

        @Test
        @DisplayName("Should logout all devices and blacklist current token")
        void logoutAllDevices_ShouldBlacklistTokenAndRevokeAllSessions() {
            authenticationService.logoutAllDevices(testUserId, "access-token");

            verify(tokenService).blacklistToken("access-token");
            verify(tokenService).revokeAllSessions(testUserId);
            verify(auditLogService).log(eq(testUserId), eq("LOGOUT_ALL"), anyString(), isNull());
        }
    }

    // ==================== VERIFY EMAIL TESTS ====================
    @Nested
    @DisplayName("Verify Email")
    class VerifyEmailTests {

        @Test
        @DisplayName("Should throw InvalidTokenException for bad token")
        void verifyEmail_WithInvalidToken_ShouldThrow() {
            when(verificationTokenRepository.findByTokenAndTokenType(anyString(), any()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authenticationService.verifyEmail("bad-token"))
                    .isInstanceOf(InvalidTokenException.class);
        }
    }

    // ==================== REFRESH TOKEN TESTS ====================
    @Nested
    @DisplayName("Refresh Token")
    class RefreshTokenTests {

        @Test
        @DisplayName("Should throw InvalidTokenException for invalid refresh token")
        void refreshToken_WithInvalidToken_ShouldThrow() {
            var request = com.minh.ticket_booking.auth.dto.request.RefreshTokenRequest.builder()
                    .refreshToken("bad-token").build();

            when(jwtTokenProvider.validateRefreshToken("bad-token")).thenReturn(false);

            assertThatThrownBy(() -> authenticationService.refreshToken(request))
                    .isInstanceOf(InvalidTokenException.class);
        }
    }
}
