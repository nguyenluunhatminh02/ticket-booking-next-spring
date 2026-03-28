package com.minh.ticket_booking.auth.controller;

import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.dto.request.*;
import com.minh.ticket_booking.auth.dto.response.AuthResponse;
import com.minh.ticket_booking.auth.exception.*;
import com.minh.ticket_booking.auth.security.*;
import com.minh.ticket_booking.auth.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("AuthController Integration Tests")
class AuthControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private AuthenticationService authenticationService;
    @MockitoBean private PasswordService passwordService;
    @MockitoBean private TokenService tokenService;
    @MockitoBean private LoginAttemptService loginAttemptService;
    @MockitoBean private AuditLogService auditLogService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private UserPrincipal testUserPrincipal;
    private UUID testUserId;

    @BeforeEach
    void setUp() {
        testUserId = UUID.randomUUID();
        testUserPrincipal = new UserPrincipal(
                testUserId, "test@example.com", "encoded", "Test", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /** Sets up SecurityContext so @AuthenticationPrincipal resolves correctly */
    private void authenticateAs(UserPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    // ==================== LOGIN ====================
    @Nested
    @DisplayName("POST /api/v1/auth/login")
    class LoginEndpointTests {

        @Test
        @DisplayName("Should return 200 with auth response on valid login")
        void login_WithValidCredentials_ShouldReturn200() throws Exception {
            LoginRequest request = LoginRequest.builder()
                    .email("test@example.com")
                    .password("TestPassword@123")
                    .build();

            AuthResponse authResponse = AuthResponse.of(
                    "access-token", "refresh-token", 900,
                    AuthResponse.UserInfo.builder()
                            .id(testUserId.toString()).email("test@example.com")
                            .firstName("Test").lastName("User")
                            .roles(Set.of("USER")).mfaEnabled(false)
                            .build());

            when(authenticationService.login(any(LoginRequest.class), any())).thenReturn(authResponse);

            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("User-Agent", "Mozilla/5.0")
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.accessToken").value("access-token"))
                    .andExpect(jsonPath("$.data.refreshToken").value("refresh-token"));
        }

        @Test
        @DisplayName("Should return 400 for empty request body")
        void login_WithEmptyBody_ShouldReturn400() throws Exception {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Should return 400 for invalid email format")
        void login_WithInvalidEmail_ShouldReturn400() throws Exception {
            LoginRequest request = LoginRequest.builder()
                    .email("not-an-email")
                    .password("TestPassword@123")
                    .build();

            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }
    }

    // ==================== REGISTER ====================
    @Nested
    @DisplayName("POST /api/v1/auth/register")
    class RegisterEndpointTests {

        @Test
        @DisplayName("Should return 201 on successful registration")
        void register_WithValidData_ShouldReturn201() throws Exception {
            RegisterRequest request = RegisterRequest.builder()
                    .firstName("John").lastName("Doe")
                    .email("john@example.com")
                    .password("StrongPass@123")
                    .confirmPassword("StrongPass@123")
                    .build();

            AuthResponse authResponse = AuthResponse.of(
                    null, null, 0,
                    AuthResponse.UserInfo.builder()
                            .id(UUID.randomUUID().toString()).email("john@example.com")
                            .firstName("John").lastName("Doe")
                            .roles(Set.of("USER")).mfaEnabled(false)
                            .build());

            when(authenticationService.register(any(RegisterRequest.class))).thenReturn(authResponse);

            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true));
        }

        @Test
        @DisplayName("Should return 400 for missing required fields")
        void register_WithMissingFields_ShouldReturn400() throws Exception {
            String body = """
                    {"email":"john@example.com","password":"Pass@123","confirmPassword":"Pass@123"}
                    """;

            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Should return 409 for duplicate email")
        void register_WithDuplicateEmail_ShouldReturn409() throws Exception {
            RegisterRequest request = RegisterRequest.builder()
                    .firstName("John").lastName("Doe")
                    .email("existing@example.com")
                    .password("StrongPass@123")
                    .confirmPassword("StrongPass@123")
                    .build();

            when(authenticationService.register(any()))
                    .thenThrow(new ResourceAlreadyExistsException("User", "email", "existing@example.com"));

            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isConflict());
        }
    }

    // ==================== LOGOUT ====================
    @Nested
    @DisplayName("POST /api/v1/auth/logout")
    class LogoutEndpointTests {

        @Test
        @DisplayName("Should return 200 on successful logout")
        void logout_ShouldReturn200() throws Exception {
            authenticateAs(testUserPrincipal);
            when(jwtTokenProvider.getDeviceIdFromToken(anyString())).thenReturn("device-1");

            mockMvc.perform(post("/api/v1/auth/logout")
                            .header("Authorization", "Bearer valid-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.message").value("Logged out successfully"));

            verify(authenticationService).logout("valid-token", "device-1");
        }
    }

    // ==================== LOGOUT ALL ====================
    @Nested
    @DisplayName("POST /api/v1/auth/logout-all")
    class LogoutAllEndpointTests {

        @Test
        @DisplayName("Should return 200 and pass token to service")
        void logoutAll_ShouldReturn200AndBlacklistToken() throws Exception {
            authenticateAs(testUserPrincipal);

            mockMvc.perform(post("/api/v1/auth/logout-all")
                            .header("Authorization", "Bearer current-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.message").value("Logged out from all devices"));

            verify(authenticationService).logoutAllDevices(testUserId, "current-token");
        }
    }

    // ==================== REFRESH TOKEN ====================
    @Nested
    @DisplayName("POST /api/v1/auth/refresh-token")
    class RefreshTokenEndpointTests {

        @Test
        @DisplayName("Should return 400 for missing refresh token")
        void refreshToken_WithMissingToken_ShouldReturn400() throws Exception {
            mockMvc.perform(post("/api/v1/auth/refresh-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest());
        }
    }

    // ==================== VERIFY EMAIL ====================
    @Nested
    @DisplayName("GET /api/v1/auth/verify-email")
    class VerifyEmailEndpointTests {

        @Test
        @DisplayName("Should return 200 for valid token")
        void verifyEmail_WithValidToken_ShouldReturn200() throws Exception {
            doNothing().when(authenticationService).verifyEmail("valid-token");

            mockMvc.perform(get("/api/v1/auth/verify-email")
                            .param("token", "valid-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        @Test
        @DisplayName("Should return 401 for invalid token")
        void verifyEmail_WithInvalidToken_ShouldReturn401() throws Exception {
            doThrow(new InvalidTokenException("bad token"))
                    .when(authenticationService).verifyEmail("bad-token");

            mockMvc.perform(get("/api/v1/auth/verify-email")
                            .param("token", "bad-token"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // ==================== FORGOT PASSWORD ====================
    @Nested
    @DisplayName("POST /api/v1/auth/forgot-password")
    class ForgotPasswordEndpointTests {

        @Test
        @DisplayName("Should return 200 regardless of email existence (security)")
        void forgotPassword_ShouldAlwaysReturn200() throws Exception {
            ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                    .email("any@example.com").build();

            mockMvc.perform(post("/api/v1/auth/forgot-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }
    }

    // ==================== CHANGE PASSWORD ====================
    @Nested
    @DisplayName("POST /api/v1/auth/change-password")
    class ChangePasswordEndpointTests {

        @Test
        @DisplayName("Should return 200 on valid password change")
        void changePassword_WithValidData_ShouldReturn200() throws Exception {
            authenticateAs(testUserPrincipal);
            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .currentPassword("OldP@ssword123")
                    .newPassword("NewP@ssword123")
                    .confirmPassword("NewP@ssword123")
                    .logoutAllDevices(false)
                    .build();

            mockMvc.perform(post("/api/v1/auth/change-password")
                            .header("X-Device-Id", "device-1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));

            verify(passwordService).changePassword(eq(testUserId), any(ChangePasswordRequest.class), eq("device-1"));
        }

        @Test
        @DisplayName("Should return 400 for wrong current password")
        void changePassword_WrongCurrentPassword_ShouldReturn400() throws Exception {
            authenticateAs(testUserPrincipal);
            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .currentPassword("wrong")
                    .newPassword("NewP@ssword123")
                    .confirmPassword("NewP@ssword123")
                    .build();

            doThrow(PasswordValidationException.incorrectCurrentPassword())
                    .when(passwordService).changePassword(any(), any(), any());

            mockMvc.perform(post("/api/v1/auth/change-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }
    }
}
