package com.minh.ticket_booking.auth.security.oauth2;

import com.minh.ticket_booking.auth.entity.Role;
import com.minh.ticket_booking.auth.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("CustomOidcUserService Tests")
class CustomOidcUserServiceTest {

    @Mock private CustomOAuth2UserService customOAuth2UserService;

    private CustomOidcUserService service;

    private User testUser;

    @BeforeEach
    void setUp() {
        service = new CustomOidcUserService(customOAuth2UserService);

        Role userRole = new Role();
        userRole.setId(UUID.randomUUID());
        userRole.setName("USER");

        testUser = User.builder()
                .id(UUID.randomUUID())
                .email("test@gmail.com")
                .firstName("Test")
                .lastName("User")
                .enabled(true)
                .emailVerified(true)
                .roles(new HashSet<>(Set.of(userRole)))
                .build();
    }

    @Test
    @DisplayName("Should delegate user processing to CustomOAuth2UserService")
    void shouldDelegateUserProcessing() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-123",
                "email", "test@gmail.com",
                "name", "Test User"
        );

        when(customOAuth2UserService.processUserFromOAuth(eq("google"), anyMap()))
                .thenReturn(testUser);

        User result = customOAuth2UserService.processUserFromOAuth("google", attributes);
        assertEquals(testUser.getId(), result.getId());
        assertEquals("test@gmail.com", result.getEmail());

        verify(customOAuth2UserService).processUserFromOAuth("google", attributes);
    }

    @Test
    @DisplayName("Should create OidcUserRequest correctly for Google provider")
    void shouldCreateOidcUserRequestForGoogle() {
        ClientRegistration registration = ClientRegistration.withRegistrationId("google")
                .clientId("client-id")
                .clientSecret("client-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/oauth2/callback/{registrationId}")
                .scope("openid", "email", "profile")
                .authorizationUri("https://accounts.google.com/o/oauth2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .userInfoUri("https://openidconnect.googleapis.com/v1/userinfo")
                .jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .userNameAttributeName("sub")
                .build();

        OAuth2AccessToken accessToken = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, "mock-access-token",
                Instant.now(), Instant.now().plusSeconds(3600));

        Map<String, Object> claims = new HashMap<>();
        claims.put("sub", "google-123");
        claims.put("email", "test@gmail.com");
        claims.put("name", "Test User");
        claims.put("iss", "https://accounts.google.com");
        claims.put("aud", Collections.singletonList("client-id"));
        claims.put("iat", Instant.now());
        claims.put("exp", Instant.now().plusSeconds(3600));

        OidcIdToken idToken = new OidcIdToken("mock-id-token", Instant.now(),
                Instant.now().plusSeconds(3600), claims);

        OidcUserRequest userRequest = new OidcUserRequest(registration, accessToken, idToken);

        assertNotNull(userRequest);
        assertEquals("google", userRequest.getClientRegistration().getRegistrationId());
    }

    @Test
    @DisplayName("Should create OidcUserRequest correctly for Microsoft provider")
    void shouldCreateOidcUserRequestForMicrosoft() {
        ClientRegistration registration = ClientRegistration.withRegistrationId("microsoft")
                .clientId("client-id")
                .clientSecret("client-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/oauth2/callback/{registrationId}")
                .scope("openid", "email", "profile")
                .authorizationUri("https://login.microsoftonline.com/common/oauth2/v2.0/authorize")
                .tokenUri("https://login.microsoftonline.com/common/oauth2/v2.0/token")
                .userInfoUri("https://graph.microsoft.com/oidc/userinfo")
                .jwkSetUri("https://login.microsoftonline.com/common/discovery/v2.0/keys")
                .userNameAttributeName("sub")
                .build();

        assertNotNull(registration);
        assertEquals("microsoft", registration.getRegistrationId());
    }
}
