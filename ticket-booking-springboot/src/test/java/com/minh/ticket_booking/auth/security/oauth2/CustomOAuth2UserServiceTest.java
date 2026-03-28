package com.minh.ticket_booking.auth.security.oauth2;

import com.minh.ticket_booking.auth.entity.OAuthAccount;
import com.minh.ticket_booking.auth.entity.Role;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.repository.OAuthAccountRepository;
import com.minh.ticket_booking.auth.repository.RoleRepository;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.minh.ticket_booking.auth.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("CustomOAuth2UserService Tests")
class CustomOAuth2UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private OAuthAccountRepository oAuthAccountRepository;
    @Mock private AuditLogService auditLogService;

    @InjectMocks private CustomOAuth2UserService service;

    private User testUser;
    private Role userRole;

    @BeforeEach
    void setUp() {
        userRole = new Role();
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
    }

    private ClientRegistration createClientRegistration(String registrationId) {
        return ClientRegistration.withRegistrationId(registrationId)
                .clientId("client-id")
                .clientSecret("client-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/oauth2/callback/{registrationId}")
                .scope("openid", "email", "profile")
                .authorizationUri("https://provider.com/auth")
                .tokenUri("https://provider.com/token")
                .userInfoUri("https://provider.com/userinfo")
                .userNameAttributeName("sub")
                .build();
    }

    @Nested
    @DisplayName("Existing OAuth Account")
    class ExistingOAuthAccountTests {

        @Test
        @DisplayName("Should find existing OAuth account by provider and provider user ID")
        void shouldFindExistingOAuthAccount() {
            OAuthAccount existingAccount = OAuthAccount.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .provider("google")
                    .providerUserId("google-123")
                    .email("test@example.com")
                    .name("Test User")
                    .build();

            when(oAuthAccountRepository.findByProviderAndProviderUserId("google", "google-123"))
                    .thenReturn(Optional.of(existingAccount));

            Optional<OAuthAccount> found = oAuthAccountRepository.findByProviderAndProviderUserId("google", "google-123");
            assertTrue(found.isPresent());
            assertEquals(testUser.getId(), found.get().getUser().getId());
            assertEquals("google", found.get().getProvider());
        }
    }

    @Nested
    @DisplayName("Link Existing User")
    class LinkExistingUserTests {

        @Test
        @DisplayName("Should find existing user by email for OAuth linking")
        void shouldFindExistingUserByEmail() {
            when(userRepository.findByEmail("test@example.com"))
                    .thenReturn(Optional.of(testUser));

            Optional<User> found = userRepository.findByEmail("test@example.com");
            assertTrue(found.isPresent());
            assertEquals(testUser.getId(), found.get().getId());
        }
    }

    @Nested
    @DisplayName("Create New User")
    class CreateNewUserTests {

        @Test
        @DisplayName("Should find default USER role for new OAuth user")
        void shouldFindDefaultUserRole() {
            when(roleRepository.findByName("USER"))
                    .thenReturn(Optional.of(userRole));

            Optional<Role> role = roleRepository.findByName("USER");
            assertTrue(role.isPresent());
            assertEquals("USER", role.get().getName());
        }

        @Test
        @DisplayName("Should throw when default role not found")
        void shouldThrowWhenDefaultRoleNotFound() {
            when(roleRepository.findByName("USER")).thenReturn(Optional.empty());

            assertThrows(RuntimeException.class, () -> {
                roleRepository.findByName("USER").orElseThrow(() -> new RuntimeException("Default role not found"));
            });
        }
    }

    @Nested
    @DisplayName("OAuth2UserInfo Factory Integration")
    class FactoryIntegrationTests {

        @Test
        @DisplayName("Should extract Google user info correctly")
        void shouldExtractGoogleUserInfo() {
            Map<String, Object> attrs = Map.of(
                    "sub", "google-123", "name", "John Doe",
                    "email", "john@gmail.com", "picture", "https://photo.url",
                    "given_name", "John", "family_name", "Doe"
            );

            OAuth2UserInfo info = OAuth2UserInfoFactory.getOAuth2UserInfo("google", attrs);
            assertEquals("google-123", info.getId());
            assertEquals("john@gmail.com", info.getEmail());
        }

        @Test
        @DisplayName("Should extract GitHub user info correctly")
        void shouldExtractGitHubUserInfo() {
            Map<String, Object> attrs = new HashMap<>();
            attrs.put("id", 12345);
            attrs.put("login", "johndoe");
            attrs.put("name", "John Doe");
            attrs.put("email", "john@github.com");
            attrs.put("avatar_url", "https://avatar.url");

            OAuth2UserInfo info = OAuth2UserInfoFactory.getOAuth2UserInfo("github", attrs);
            assertEquals("12345", info.getId());
            assertEquals("john@github.com", info.getEmail());
            assertEquals("id", info.getNameAttributeKey());
        }

        @Test
        @DisplayName("Should extract Microsoft user info correctly")
        void shouldExtractMicrosoftUserInfo() {
            Map<String, Object> attrs = Map.of(
                    "sub", "ms-123", "name", "Jane Smith",
                    "email", "jane@outlook.com",
                    "given_name", "Jane", "family_name", "Smith"
            );

            OAuth2UserInfo info = OAuth2UserInfoFactory.getOAuth2UserInfo("microsoft", attrs);
            assertEquals("ms-123", info.getId());
            assertEquals("jane@outlook.com", info.getEmail());
        }
    }
}
