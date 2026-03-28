package com.minh.ticket_booking.auth.controller;

import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.dto.request.UpdateProfileRequest;
import com.minh.ticket_booking.auth.entity.Role;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.minh.ticket_booking.auth.security.*;
import com.minh.ticket_booking.auth.service.AuthenticationService;
import com.minh.ticket_booking.auth.service.TokenService;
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

import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UserController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("UserController Integration Tests")
class UserControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private AuthenticationService authenticationService;
    @MockitoBean private TokenService tokenService;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;

    private UserPrincipal userPrincipal;
    private UserPrincipal adminPrincipal;
    private UUID userId;
    private User testUser;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        Role userRole = Role.builder().id(UUID.randomUUID()).name("USER").build();

        testUser = User.builder()
                .id(userId).email("user@example.com")
                .passwordHash("encoded").firstName("Test").lastName("User")
                .roles(new HashSet<>(Set.of(userRole)))
                .enabled(true).emailVerified(true).accountLocked(false).mfaEnabled(false)
                .build();

        userPrincipal = new UserPrincipal(
                userId, "user@example.com", "encoded", "Test", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        adminPrincipal = new UserPrincipal(
                UUID.randomUUID(), "admin@example.com", "encoded", "Admin", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(UserPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    // ==================== GET /users/me ====================
    @Nested
    @DisplayName("GET /api/v1/users/me")
    class GetCurrentUserTests {

        @Test
        @DisplayName("Should return current user profile")
        void getCurrentUser_ShouldReturnProfile() throws Exception {
            authenticateAs(userPrincipal);
            when(userRepository.findByIdWithRolesAndPermissions(userId))
                    .thenReturn(Optional.of(testUser));

            mockMvc.perform(get("/api/v1/users/me"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.email").value("user@example.com"));
        }
    }

    // ==================== PUT /users/me ====================
    @Nested
    @DisplayName("PUT /api/v1/users/me")
    class UpdateProfileTests {

        @Test
        @DisplayName("Should update profile successfully")
        void updateProfile_ShouldReturn200() throws Exception {
            authenticateAs(userPrincipal);
            UpdateProfileRequest request = UpdateProfileRequest.builder()
                    .firstName("Updated").lastName("Name").build();

            User updatedUser = User.builder()
                    .id(userId).email("user@example.com")
                    .passwordHash("encoded").firstName("Updated").lastName("Name")
                    .roles(new HashSet<>(Set.of(Role.builder().id(UUID.randomUUID()).name("USER").build())))
                    .enabled(true).emailVerified(true).accountLocked(false).mfaEnabled(false)
                    .build();

            when(authenticationService.updateProfile(eq(userId), any(UpdateProfileRequest.class)))
                    .thenReturn(updatedUser);

            mockMvc.perform(put("/api/v1/users/me")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.firstName").value("Updated"));
        }
    }

    // ==================== GET /users/{id} (Admin) ====================
    @Nested
    @DisplayName("GET /api/v1/users/{id}")
    class GetUserByIdTests {

        @Test
        @DisplayName("Should return user for admin access")
        void getUserById_AsAdmin_ShouldReturn200() throws Exception {
            authenticateAs(adminPrincipal);
            UUID targetId = UUID.randomUUID();
            User targetUser = User.builder()
                    .id(targetId).email("target@example.com")
                    .passwordHash("encoded").firstName("Target").lastName("User")
                    .roles(new HashSet<>(Set.of(Role.builder().id(UUID.randomUUID()).name("USER").build())))
                    .enabled(true).emailVerified(true).accountLocked(false).mfaEnabled(false)
                    .build();

            when(userRepository.findById(targetId)).thenReturn(Optional.of(targetUser));

            mockMvc.perform(get("/api/v1/users/" + targetId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.email").value("target@example.com"));
        }
    }
}
