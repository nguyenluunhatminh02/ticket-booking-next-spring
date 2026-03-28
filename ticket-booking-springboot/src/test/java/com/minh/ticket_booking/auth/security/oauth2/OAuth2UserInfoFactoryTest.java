package com.minh.ticket_booking.auth.security.oauth2;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("OAuth2UserInfoFactory Tests")
class OAuth2UserInfoFactoryTest {

    @Nested
    @DisplayName("Google Provider")
    class GoogleProviderTests {

        @Test
        @DisplayName("Should create GoogleOAuth2UserInfo for 'google' registration")
        void shouldCreateGoogleUserInfo() {
            Map<String, Object> attrs = Map.of(
                    "sub", "google-123",
                    "name", "John Doe",
                    "email", "john@gmail.com",
                    "picture", "https://lh3.googleusercontent.com/photo.jpg",
                    "given_name", "John",
                    "family_name", "Doe"
            );

            OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo("google", attrs);

            assertInstanceOf(GoogleOAuth2UserInfo.class, userInfo);
            assertEquals("google-123", userInfo.getId());
            assertEquals("John Doe", userInfo.getName());
            assertEquals("john@gmail.com", userInfo.getEmail());
            assertEquals("https://lh3.googleusercontent.com/photo.jpg", userInfo.getImageUrl());
            assertEquals("John", userInfo.getFirstName());
            assertEquals("Doe", userInfo.getLastName());
            assertEquals("sub", userInfo.getNameAttributeKey());
        }

        @Test
        @DisplayName("Should be case insensitive for Google")
        void shouldBeCaseInsensitiveForGoogle() {
            Map<String, Object> attrs = Map.of("sub", "123", "name", "Test", "email", "test@test.com");
            OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo("GOOGLE", attrs);
            assertInstanceOf(GoogleOAuth2UserInfo.class, userInfo);
        }
    }

    @Nested
    @DisplayName("GitHub Provider")
    class GitHubProviderTests {

        @Test
        @DisplayName("Should create GitHubOAuth2UserInfo for 'github' registration")
        void shouldCreateGitHubUserInfo() {
            Map<String, Object> attrs = new HashMap<>();
            attrs.put("id", 12345);
            attrs.put("login", "johndoe");
            attrs.put("name", "John Doe");
            attrs.put("email", "john@github.com");
            attrs.put("avatar_url", "https://avatars.githubusercontent.com/u/12345");

            OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo("github", attrs);

            assertInstanceOf(GitHubOAuth2UserInfo.class, userInfo);
            assertEquals("12345", userInfo.getId());
            assertEquals("John Doe", userInfo.getName());
            assertEquals("john@github.com", userInfo.getEmail());
            assertEquals("https://avatars.githubusercontent.com/u/12345", userInfo.getImageUrl());
            assertEquals("John", userInfo.getFirstName());
            assertEquals("Doe", userInfo.getLastName());
            assertEquals("id", userInfo.getNameAttributeKey());
        }

        @Test
        @DisplayName("Should use login as name when name is null")
        void shouldUseLoginWhenNameIsNull() {
            Map<String, Object> attrs = new HashMap<>();
            attrs.put("id", 99999);
            attrs.put("login", "devuser");
            attrs.put("email", "dev@github.com");
            attrs.put("avatar_url", "https://avatars.githubusercontent.com/u/99999");

            OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo("github", attrs);

            assertEquals("devuser", userInfo.getName());
            assertEquals("devuser", userInfo.getFirstName());
            assertNull(userInfo.getLastName());
        }

        @Test
        @DisplayName("Should handle integer ID from GitHub")
        void shouldHandleIntegerId() {
            Map<String, Object> attrs = new HashMap<>();
            attrs.put("id", 42);
            attrs.put("login", "test");
            attrs.put("email", "test@test.com");

            OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo("github", attrs);
            assertEquals("42", userInfo.getId());
        }

        @Test
        @DisplayName("Should handle null ID gracefully")
        void shouldHandleNullId() {
            Map<String, Object> attrs = new HashMap<>();
            attrs.put("login", "test");
            attrs.put("email", "test@test.com");

            OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo("github", attrs);
            assertNull(userInfo.getId());
        }
    }

    @Nested
    @DisplayName("Microsoft Provider")
    class MicrosoftProviderTests {

        @Test
        @DisplayName("Should create MicrosoftOAuth2UserInfo for 'microsoft' registration")
        void shouldCreateMicrosoftUserInfo() {
            Map<String, Object> attrs = Map.of(
                    "sub", "ms-abc-123",
                    "name", "Jane Smith",
                    "email", "jane@outlook.com",
                    "given_name", "Jane",
                    "family_name", "Smith"
            );

            OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo("microsoft", attrs);

            assertInstanceOf(MicrosoftOAuth2UserInfo.class, userInfo);
            assertEquals("ms-abc-123", userInfo.getId());
            assertEquals("Jane Smith", userInfo.getName());
            assertEquals("jane@outlook.com", userInfo.getEmail());
            assertNull(userInfo.getImageUrl()); // Microsoft doesn't provide image via OIDC
            assertEquals("Jane", userInfo.getFirstName());
            assertEquals("Smith", userInfo.getLastName());
            assertEquals("sub", userInfo.getNameAttributeKey());
        }

        @Test
        @DisplayName("Should fall back to preferred_username for email")
        void shouldFallBackToPreferredUsername() {
            Map<String, Object> attrs = Map.of(
                    "sub", "ms-abc-123",
                    "name", "Jane Smith",
                    "preferred_username", "jane@contoso.com",
                    "given_name", "Jane",
                    "family_name", "Smith"
            );

            OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo("microsoft", attrs);
            assertEquals("jane@contoso.com", userInfo.getEmail());
        }
    }

    @Nested
    @DisplayName("Unsupported Provider")
    class UnsupportedProviderTests {

        @Test
        @DisplayName("Should throw for unsupported provider")
        void shouldThrowForUnsupportedProvider() {
            Map<String, Object> attrs = Map.of("id", "123");
            assertThrows(IllegalArgumentException.class,
                    () -> OAuth2UserInfoFactory.getOAuth2UserInfo("facebook", attrs));
        }

        @Test
        @DisplayName("Exception message should include provider name")
        void shouldIncludeProviderInExceptionMessage() {
            Map<String, Object> attrs = Map.of("id", "123");
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> OAuth2UserInfoFactory.getOAuth2UserInfo("twitter", attrs));
            assertTrue(ex.getMessage().contains("twitter"));
        }
    }
}
