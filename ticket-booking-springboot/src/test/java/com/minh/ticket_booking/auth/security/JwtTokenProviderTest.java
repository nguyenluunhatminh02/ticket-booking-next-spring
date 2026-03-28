package com.minh.ticket_booking.auth.security;

import com.minh.ticket_booking.auth.config.properties.JwtProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("JwtTokenProvider Unit Tests")
class JwtTokenProviderTest {

    private JwtTokenProvider jwtTokenProvider;
    private UserPrincipal testUserPrincipal;
    private UUID userId;

    @BeforeEach
    void setUp() {
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setSecret("dGVzdC1zZWNyZXQta2V5LXRoYXQtaXMtbG9uZy1lbm91Z2gtZm9yLWhzNTEyLWFsZ29yaXRobS10ZXN0aW5nLWFuZC1uZWVkcy10by1iZS1hdC1sZWFzdC02NC1ieXRlcw==");
        jwtProperties.setIssuer("auth-service-test");

        JwtProperties.AccessToken accessToken = new JwtProperties.AccessToken();
        accessToken.setExpiration(900000L); // 15 min
        jwtProperties.setAccessToken(accessToken);

        JwtProperties.RefreshToken refreshToken = new JwtProperties.RefreshToken();
        refreshToken.setExpiration(604800000L); // 7 days
        jwtProperties.setRefreshToken(refreshToken);

        jwtTokenProvider = new JwtTokenProvider(jwtProperties);

        userId = UUID.randomUUID();
        testUserPrincipal = new UserPrincipal(
                userId, "test@example.com", "encoded", "Test", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    // ==================== GENERATE ACCESS TOKEN ====================
    @Nested
    @DisplayName("Generate Access Token")
    class GenerateAccessTokenTests {

        @Test
        @DisplayName("Should generate valid access token")
        void generateAccessToken_ShouldReturnNonNullToken() {
            String token = jwtTokenProvider.generateAccessToken(testUserPrincipal, "device-1");

            assertThat(token).isNotNull().isNotEmpty();
            assertThat(jwtTokenProvider.validateToken(token)).isTrue();
            assertThat(jwtTokenProvider.validateAccessToken(token)).isTrue();
        }

        @Test
        @DisplayName("Should embed userId in access token")
        void generateAccessToken_ShouldContainUserId() {
            String token = jwtTokenProvider.generateAccessToken(testUserPrincipal, "device-1");

            UUID extractedUserId = jwtTokenProvider.getUserIdFromToken(token);
            assertThat(extractedUserId).isEqualTo(userId);
        }

        @Test
        @DisplayName("Should embed deviceId in access token")
        void generateAccessToken_ShouldContainDeviceId() {
            String token = jwtTokenProvider.generateAccessToken(testUserPrincipal, "my-device");

            String extractedDeviceId = jwtTokenProvider.getDeviceIdFromToken(token);
            assertThat(extractedDeviceId).isEqualTo("my-device");
        }

        @Test
        @DisplayName("Should have ACCESS type")
        void generateAccessToken_ShouldHaveAccessType() {
            String token = jwtTokenProvider.generateAccessToken(testUserPrincipal, "device-1");

            assertThat(jwtTokenProvider.getTokenType(token)).isEqualTo("ACCESS");
        }
    }

    // ==================== GENERATE REFRESH TOKEN ====================
    @Nested
    @DisplayName("Generate Refresh Token")
    class GenerateRefreshTokenTests {

        @Test
        @DisplayName("Should generate valid refresh token")
        void generateRefreshToken_ShouldReturnValidToken() {
            String token = jwtTokenProvider.generateRefreshToken(testUserPrincipal, "device-1", false);

            assertThat(token).isNotNull().isNotEmpty();
            assertThat(jwtTokenProvider.validateToken(token)).isTrue();
            assertThat(jwtTokenProvider.validateRefreshToken(token)).isTrue();
        }

        @Test
        @DisplayName("Should have REFRESH type")
        void generateRefreshToken_ShouldHaveRefreshType() {
            String token = jwtTokenProvider.generateRefreshToken(testUserPrincipal, "device-1", false);

            assertThat(jwtTokenProvider.getTokenType(token)).isEqualTo("REFRESH");
        }

        @Test
        @DisplayName("Refresh token should not pass access token validation")
        void generateRefreshToken_ShouldNotPassAccessTokenValidation() {
            String token = jwtTokenProvider.generateRefreshToken(testUserPrincipal, "device-1", false);

            assertThat(jwtTokenProvider.validateAccessToken(token)).isFalse();
        }
    }

    // ==================== GENERATE MFA TOKEN ====================
    @Nested
    @DisplayName("Generate MFA Token")
    class GenerateMfaTokenTests {

        @Test
        @DisplayName("Should generate MFA pending token")
        void generateMfaToken_ShouldReturnValidToken() {
            String token = jwtTokenProvider.generateMfaToken(userId);

            assertThat(token).isNotNull().isNotEmpty();
            assertThat(jwtTokenProvider.validateToken(token)).isTrue();
            assertThat(jwtTokenProvider.getTokenType(token)).isEqualTo("MFA_PENDING");
        }

        @Test
        @DisplayName("MFA token should contain userId")
        void generateMfaToken_ShouldContainUserId() {
            String token = jwtTokenProvider.generateMfaToken(userId);

            assertThat(jwtTokenProvider.getUserIdFromToken(token)).isEqualTo(userId);
        }
    }

    // ==================== VALIDATE TOKEN ====================
    @Nested
    @DisplayName("Validate Token")
    class ValidateTokenTests {

        @Test
        @DisplayName("Should return false for invalid token")
        void validateToken_WithInvalidToken_ShouldReturnFalse() {
            assertThat(jwtTokenProvider.validateToken("invalid.token.here")).isFalse();
        }

        @Test
        @DisplayName("Should return false for null token")
        void validateToken_WithNull_ShouldReturnFalse() {
            assertThat(jwtTokenProvider.validateToken(null)).isFalse();
        }

        @Test
        @DisplayName("Should return false for empty token")
        void validateToken_WithEmpty_ShouldReturnFalse() {
            assertThat(jwtTokenProvider.validateToken("")).isFalse();
        }
    }

    // ==================== TOKEN ID ====================
    @Nested
    @DisplayName("Token ID (JTI)")
    class TokenIdTests {

        @Test
        @DisplayName("Each token should have a unique JTI")
        void generateAccessToken_ShouldHaveUniqueJti() {
            String token1 = jwtTokenProvider.generateAccessToken(testUserPrincipal, "device-1");
            String token2 = jwtTokenProvider.generateAccessToken(testUserPrincipal, "device-1");

            String jti1 = jwtTokenProvider.getTokenId(token1);
            String jti2 = jwtTokenProvider.getTokenId(token2);

            assertThat(jti1).isNotEqualTo(jti2);
        }
    }

    // ==================== REMAINING TIME ====================
    @Nested
    @DisplayName("Remaining Time")
    class RemainingTimeTests {

        @Test
        @DisplayName("Newly generated token should have positive remaining time")
        void getRemainingTime_ForNewToken_ShouldBePositive() {
            String token = jwtTokenProvider.generateAccessToken(testUserPrincipal, "device-1");

            long remaining = jwtTokenProvider.getRemainingTimeMillis(token);
            assertThat(remaining).isPositive();
            assertThat(remaining).isLessThanOrEqualTo(900000L); // ≤ 15 min
        }
    }

    // ==================== EXPIRATION ====================
    @Nested
    @DisplayName("Expiration Getters")
    class ExpirationGetterTests {

        @Test
        @DisplayName("Should return correct access token expiration")
        void getAccessTokenExpirationMs_ShouldReturnConfigured() {
            assertThat(jwtTokenProvider.getAccessTokenExpirationMs()).isEqualTo(900000L);
        }

        @Test
        @DisplayName("Should return correct refresh token expiration")
        void getRefreshTokenExpirationMs_ShouldReturnConfigured() {
            assertThat(jwtTokenProvider.getRefreshTokenExpirationMs()).isEqualTo(604800000L);
        }
    }
}
