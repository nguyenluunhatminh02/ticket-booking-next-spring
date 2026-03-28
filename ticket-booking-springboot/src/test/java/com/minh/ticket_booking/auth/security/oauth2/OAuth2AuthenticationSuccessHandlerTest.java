package com.minh.ticket_booking.auth.security.oauth2;

import com.minh.ticket_booking.auth.entity.Role;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.JwtTokenProvider;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.auth.service.DeviceService;
import com.minh.ticket_booking.auth.service.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OAuth2AuthenticationSuccessHandler Tests")
class OAuth2AuthenticationSuccessHandlerTest {

    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private TokenService tokenService;
    @Mock private DeviceService deviceService;
    @Mock private HttpServletRequest request;
    @Mock private HttpServletResponse response;
    @Mock private Authentication authentication;

    @InjectMocks
    private OAuth2AuthenticationSuccessHandler handler;

    private CustomOAuth2User customOAuth2User;
    private User testUser;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(handler, "redirectUri", "http://localhost:3000/oauth2/redirect");

        Role userRole = new Role();
        userRole.setId(UUID.randomUUID());
        userRole.setName("USER");

        testUser = User.builder()
                .id(UUID.randomUUID())
                .email("test@example.com")
                .firstName("Test")
                .lastName("User")
                .enabled(true)
                .emailVerified(true)
                .roles(new HashSet<>(Set.of(userRole)))
                .build();

        Map<String, Object> attributes = Map.of(
                "sub", "google-123",
                "name", "Test User",
                "email", "test@example.com"
        );

        customOAuth2User = new CustomOAuth2User(testUser, attributes, "sub");

        // Stub response.encodeRedirectURL to return input (DefaultRedirectStrategy calls this)
        lenient().when(response.encodeRedirectURL(anyString())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("Should generate JWT tokens on success")
    void shouldGenerateJwtTokensOnSuccess() throws Exception {
        when(authentication.getPrincipal()).thenReturn(customOAuth2User);
        when(jwtTokenProvider.generateAccessToken(any(UserPrincipal.class), anyString()))
                .thenReturn("mock-access-token");
        when(jwtTokenProvider.generateRefreshToken(any(UserPrincipal.class), anyString()))
                .thenReturn("mock-refresh-token");
        when(jwtTokenProvider.getAccessTokenExpirationMs()).thenReturn(900000L);

        handler.onAuthenticationSuccess(request, response, authentication);

        verify(jwtTokenProvider).generateAccessToken(any(UserPrincipal.class), anyString());
        verify(jwtTokenProvider).generateRefreshToken(any(UserPrincipal.class), anyString());
    }

    @Test
    @DisplayName("Should store refresh token")
    void shouldStoreRefreshToken() throws Exception {
        when(authentication.getPrincipal()).thenReturn(customOAuth2User);
        when(jwtTokenProvider.generateAccessToken(any(UserPrincipal.class), anyString()))
                .thenReturn("access-token");
        when(jwtTokenProvider.generateRefreshToken(any(UserPrincipal.class), anyString()))
                .thenReturn("refresh-token");
        when(jwtTokenProvider.getAccessTokenExpirationMs()).thenReturn(900000L);

        handler.onAuthenticationSuccess(request, response, authentication);

        verify(tokenService).storeRefreshToken(eq(testUser.getId()), anyString(), eq("refresh-token"));
    }

    @Test
    @DisplayName("Should register device on OAuth login")
    void shouldRegisterDeviceOnOAuthLogin() throws Exception {
        when(authentication.getPrincipal()).thenReturn(customOAuth2User);
        when(jwtTokenProvider.generateAccessToken(any(UserPrincipal.class), anyString()))
                .thenReturn("access-token");
        when(jwtTokenProvider.generateRefreshToken(any(UserPrincipal.class), anyString()))
                .thenReturn("refresh-token");
        when(jwtTokenProvider.getAccessTokenExpirationMs()).thenReturn(900000L);

        handler.onAuthenticationSuccess(request, response, authentication);

        verify(deviceService).registerDevice(eq(testUser.getId()), anyString(),
                eq("OAuth Login"), eq("WEB"), eq(request));
    }

    @Test
    @DisplayName("Should redirect to frontend with tokens")
    void shouldRedirectToFrontendWithTokens() throws Exception {
        when(authentication.getPrincipal()).thenReturn(customOAuth2User);
        when(jwtTokenProvider.generateAccessToken(any(UserPrincipal.class), anyString()))
                .thenReturn("access-token-123");
        when(jwtTokenProvider.generateRefreshToken(any(UserPrincipal.class), anyString()))
                .thenReturn("refresh-token-456");
        when(jwtTokenProvider.getAccessTokenExpirationMs()).thenReturn(900000L);

        handler.onAuthenticationSuccess(request, response, authentication);

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(response).sendRedirect(urlCaptor.capture());

        String redirectUrl = urlCaptor.getValue();
        assertTrue(redirectUrl.startsWith("http://localhost:3000/oauth2/redirect"));
        assertTrue(redirectUrl.contains("access_token=access-token-123"));
        assertTrue(redirectUrl.contains("refresh_token=refresh-token-456"));
        assertTrue(redirectUrl.contains("token_type=Bearer"));
        assertTrue(redirectUrl.contains("expires_in=900"));
    }

    @Test
    @DisplayName("Should handle OIDC user (Google/Microsoft) correctly")
    void shouldHandleOidcUserCorrectly() throws Exception {
        // Create OIDC user (as returned by CustomOidcUserService for Google/Microsoft)
        Map<String, Object> claims = new HashMap<>();
        claims.put("sub", "google-456");
        claims.put("email", "oidc@example.com");
        claims.put("name", "OIDC User");
        claims.put("iss", "https://accounts.google.com");
        claims.put("aud", Collections.singletonList("client-id"));
        claims.put("iat", Instant.now());
        claims.put("exp", Instant.now().plusSeconds(3600));

        OidcIdToken idToken = new OidcIdToken("mock-id-token", Instant.now(),
                Instant.now().plusSeconds(3600), claims);
        OidcUser baseOidcUser = new DefaultOidcUser(Collections.emptyList(), idToken);
        CustomOidcUser customOidcUser = new CustomOidcUser(testUser, baseOidcUser);

        when(authentication.getPrincipal()).thenReturn(customOidcUser);
        when(jwtTokenProvider.generateAccessToken(any(UserPrincipal.class), anyString()))
                .thenReturn("oidc-access-token");
        when(jwtTokenProvider.generateRefreshToken(any(UserPrincipal.class), anyString()))
                .thenReturn("oidc-refresh-token");
        when(jwtTokenProvider.getAccessTokenExpirationMs()).thenReturn(900000L);

        handler.onAuthenticationSuccess(request, response, authentication);

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(response).sendRedirect(urlCaptor.capture());

        String redirectUrl = urlCaptor.getValue();
        assertTrue(redirectUrl.contains("access_token=oidc-access-token"));
        assertTrue(redirectUrl.contains("refresh_token=oidc-refresh-token"));
        verify(deviceService).registerDevice(eq(testUser.getId()), anyString(),
                eq("OAuth Login"), eq("WEB"), eq(request));
    }

    @Test
    @DisplayName("Should throw exception for unsupported principal type")
    void shouldThrowForUnsupportedPrincipalType() {
        // Use a plain DefaultOAuth2User (not our custom type)
        DefaultOAuth2User plainUser = new DefaultOAuth2User(
                Collections.emptyList(), Map.of("sub", "unknown-123"), "sub");
        when(authentication.getPrincipal()).thenReturn(plainUser);

        assertThrows(OAuth2AuthenticationException.class,
                () -> handler.onAuthenticationSuccess(request, response, authentication));
    }
}
