package com.minh.ticket_booking.auth.controller;

import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.entity.OAuthAccount;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.repository.OAuthAccountRepository;
import com.minh.ticket_booking.auth.security.*;
import com.minh.ticket_booking.auth.security.oauth2.*;
import com.minh.ticket_booking.auth.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OAuth2Controller.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("OAuth2Controller Integration Tests")
class OAuth2ControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private OAuthAccountRepository oAuthAccountRepository;
    @MockitoBean private AuditLogService auditLogService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;
    @MockitoBean private CustomOAuth2UserService customOAuth2UserService;
    @MockitoBean private OAuth2AuthenticationSuccessHandler oAuth2AuthenticationSuccessHandler;
    @MockitoBean private OAuth2AuthenticationFailureHandler oAuth2AuthenticationFailureHandler;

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

    private void authenticateUser() {
        var auth = new UsernamePasswordAuthenticationToken(testUserPrincipal, null, testUserPrincipal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("GET /api/v1/auth/oauth2/providers")
    class GetProvidersTests {

        @Test
        @DisplayName("Should return list of OAuth2 providers")
        void shouldReturnProviders() throws Exception {
            mockMvc.perform(get("/api/v1/auth/oauth2/providers"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data").isArray())
                    .andExpect(jsonPath("$.data.length()").value(3))
                    .andExpect(jsonPath("$.data[0].name").value("google"))
                    .andExpect(jsonPath("$.data[0].displayName").value("Google"))
                    .andExpect(jsonPath("$.data[0].authUrl").exists())
                    .andExpect(jsonPath("$.data[1].name").value("github"))
                    .andExpect(jsonPath("$.data[1].displayName").value("GitHub"))
                    .andExpect(jsonPath("$.data[2].name").value("microsoft"))
                    .andExpect(jsonPath("$.data[2].displayName").value("Microsoft"));
        }

        @Test
        @DisplayName("Should include auth URLs for all providers")
        void shouldIncludeAuthUrls() throws Exception {
            mockMvc.perform(get("/api/v1/auth/oauth2/providers"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].authUrl").value(org.hamcrest.Matchers.containsString("/oauth2/authorize/google")))
                    .andExpect(jsonPath("$.data[1].authUrl").value(org.hamcrest.Matchers.containsString("/oauth2/authorize/github")))
                    .andExpect(jsonPath("$.data[2].authUrl").value(org.hamcrest.Matchers.containsString("/oauth2/authorize/microsoft")));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/auth/oauth2/connected-accounts")
    class GetConnectedAccountsTests {

        @Test
        @DisplayName("Should return connected accounts for authenticated user")
        void shouldReturnConnectedAccounts() throws Exception {
            authenticateUser();

            User user = User.builder().id(testUserId).email("test@example.com").build();
            OAuthAccount account = OAuthAccount.builder()
                    .id(UUID.randomUUID())
                    .user(user)
                    .provider("google")
                    .providerUserId("google-123")
                    .email("test@gmail.com")
                    .name("Test User")
                    .imageUrl("https://photo.url")
                    .createdAt(Instant.now())
                    .build();

            when(oAuthAccountRepository.findByUserId(testUserId)).thenReturn(List.of(account));

            mockMvc.perform(get("/api/v1/auth/oauth2/connected-accounts"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data").isArray())
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].provider").value("google"))
                    .andExpect(jsonPath("$.data[0].email").value("test@gmail.com"))
                    .andExpect(jsonPath("$.data[0].name").value("Test User"));
        }

        @Test
        @DisplayName("Should return empty list when no accounts connected")
        void shouldReturnEmptyListWhenNoAccounts() throws Exception {
            authenticateUser();
            when(oAuthAccountRepository.findByUserId(testUserId)).thenReturn(List.of());

            mockMvc.perform(get("/api/v1/auth/oauth2/connected-accounts"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").isArray())
                    .andExpect(jsonPath("$.data.length()").value(0));
        }

        @Test
        @DisplayName("Should return multiple connected accounts")
        void shouldReturnMultipleConnectedAccounts() throws Exception {
            authenticateUser();

            User user = User.builder().id(testUserId).email("test@example.com").build();
            OAuthAccount google = OAuthAccount.builder()
                    .id(UUID.randomUUID()).user(user).provider("google")
                    .providerUserId("g-123").email("test@gmail.com")
                    .name("Test G").createdAt(Instant.now()).build();
            OAuthAccount github = OAuthAccount.builder()
                    .id(UUID.randomUUID()).user(user).provider("github")
                    .providerUserId("gh-456").email("test@github.com")
                    .name("Test GH").createdAt(Instant.now()).build();

            when(oAuthAccountRepository.findByUserId(testUserId)).thenReturn(List.of(google, github));

            mockMvc.perform(get("/api/v1/auth/oauth2/connected-accounts"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(2));
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/auth/oauth2/connected-accounts/{provider}")
    class DisconnectAccountTests {

        @Test
        @DisplayName("Should disconnect OAuth account successfully")
        void shouldDisconnectAccount() throws Exception {
            authenticateUser();

            User user = User.builder()
                    .id(testUserId).email("test@example.com")
                    .passwordHash("encoded-password") // Has password set
                    .build();
            OAuthAccount google = OAuthAccount.builder()
                    .id(UUID.randomUUID()).user(user).provider("google")
                    .providerUserId("g-123").email("test@gmail.com")
                    .name("Test G").createdAt(Instant.now()).build();
            OAuthAccount github = OAuthAccount.builder()
                    .id(UUID.randomUUID()).user(user).provider("github")
                    .providerUserId("gh-456").email("test@github.com")
                    .name("Test GH").createdAt(Instant.now()).build();

            when(oAuthAccountRepository.findByUserId(testUserId)).thenReturn(List.of(google, github));

            mockMvc.perform(delete("/api/v1/auth/oauth2/connected-accounts/google"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.message").value("OAuth account disconnected successfully"));

            verify(oAuthAccountRepository).delete(google);
            verify(auditLogService).log(eq(testUserId), eq("OAUTH_UNLINKED"), anyString(), isNull());
        }

        @Test
        @DisplayName("Should prevent disconnecting last OAuth when no password set")
        void shouldPreventDisconnectingLastOAuthWithoutPassword() throws Exception {
            authenticateUser();

            User user = User.builder()
                    .id(testUserId).email("test@example.com")
                    .passwordHash(null) // No password
                    .build();
            OAuthAccount google = OAuthAccount.builder()
                    .id(UUID.randomUUID()).user(user).provider("google")
                    .providerUserId("g-123").email("test@gmail.com")
                    .name("Test G").createdAt(Instant.now()).build();

            when(oAuthAccountRepository.findByUserId(testUserId)).thenReturn(List.of(google));

            mockMvc.perform(delete("/api/v1/auth/oauth2/connected-accounts/google"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value("Cannot disconnect the only authentication method. Set a password first."));

            verify(oAuthAccountRepository, never()).delete(any());
        }

        @Test
        @DisplayName("Should return error when provider not found")
        void shouldReturnErrorWhenProviderNotFound() throws Exception {
            authenticateUser();

            when(oAuthAccountRepository.findByUserId(testUserId)).thenReturn(List.of());

            mockMvc.perform(delete("/api/v1/auth/oauth2/connected-accounts/facebook"))
                    .andExpect(status().isInternalServerError());
        }
    }
}
