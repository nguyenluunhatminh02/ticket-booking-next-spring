package com.minh.ticket_booking.auth.security.oauth2;

import com.minh.ticket_booking.auth.entity.Role;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("CustomOidcUser Tests")
class CustomOidcUserTest {

    private User testUser;
    private OidcUser oidcUser;

    @BeforeEach
    void setUp() {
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

        Map<String, Object> claims = new HashMap<>();
        claims.put("sub", "google-123");
        claims.put("email", "test@example.com");
        claims.put("name", "Test User");

        OidcIdToken idToken = new OidcIdToken(
                "mock-token-value",
                Instant.now(),
                Instant.now().plusSeconds(3600),
                claims
        );

        oidcUser = new DefaultOidcUser(Collections.emptyList(), idToken);
    }

    @Test
    @DisplayName("Should wrap OidcUser with UserPrincipal")
    void shouldWrapOidcUserWithUserPrincipal() {
        CustomOidcUser customOidcUser = new CustomOidcUser(testUser, oidcUser);

        UserPrincipal principal = customOidcUser.getUserPrincipal();
        assertNotNull(principal);
        assertEquals(testUser.getId(), principal.getId());
        assertEquals(testUser.getEmail(), principal.getEmail());
    }

    @Test
    @DisplayName("Should preserve OIDC token claims")
    void shouldPreserveOidcTokenClaims() {
        CustomOidcUser customOidcUser = new CustomOidcUser(testUser, oidcUser);

        assertNotNull(customOidcUser.getIdToken());
        assertEquals("google-123", customOidcUser.getIdToken().getSubject());
        assertEquals("test@example.com", customOidcUser.getIdToken().getClaim("email"));
    }

    @Test
    @DisplayName("Should have authorities from User entity")
    void shouldHaveAuthoritiesFromUserEntity() {
        CustomOidcUser customOidcUser = new CustomOidcUser(testUser, oidcUser);

        assertFalse(customOidcUser.getAuthorities().isEmpty());
        assertTrue(customOidcUser.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_USER")));
    }
}
