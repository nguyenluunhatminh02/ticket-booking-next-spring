package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.booking.config.MuxProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.security.*;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("MuxTokenService Tests")
class MuxTokenServiceTest {

    private MuxTokenService muxTokenService;
    private PublicKey publicKey;
    private static final String TEST_PLAYBACK_ID = "S84CVC01D52WJWkYhwiHsdOE8QQF1ubf7YJ014JcHJoAo";
    private static final String TEST_TOKEN_ID = "test-key-id-123";

    @BeforeEach
    void setUp() throws Exception {
        // Generate a test RSA key pair
        KeyPairGenerator keyPairGen = KeyPairGenerator.getInstance("RSA");
        keyPairGen.initialize(2048);
        KeyPair keyPair = keyPairGen.generateKeyPair();
        publicKey = keyPair.getPublic();
        PrivateKey privateKey = keyPair.getPrivate();

        // Encode private key as base64(PEM)
        String pkcs8Pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(privateKey.getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        String base64Key = Base64.getEncoder().encodeToString(pkcs8Pem.getBytes());

        MuxProperties props = new MuxProperties();
        props.setTokenId(TEST_TOKEN_ID);
        props.setPrivateKey(base64Key);
        props.setPlaybackTokenExpirySeconds(3600);

        muxTokenService = new MuxTokenService(props);
    }

    @Test
    @DisplayName("Should generate a valid playback token")
    void generatePlaybackToken_ShouldReturnValidJwt() {
        String token = muxTokenService.generatePlaybackToken(TEST_PLAYBACK_ID);

        assertNotNull(token);
        assertFalse(token.isEmpty());

        // Verify the token with the public key
        Claims claims = Jwts.parser()
                .verifyWith(publicKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        assertEquals(TEST_PLAYBACK_ID, claims.getSubject());
        assertTrue(claims.getAudience().contains("v"));
        assertNotNull(claims.getExpiration());
        assertNotNull(claims.getIssuedAt());
    }

    @Test
    @DisplayName("Should generate a valid thumbnail token")
    void generateThumbnailToken_ShouldReturnTokenWithAudienceT() {
        String token = muxTokenService.generateThumbnailToken(TEST_PLAYBACK_ID);

        assertNotNull(token);

        Claims claims = Jwts.parser()
                .verifyWith(publicKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        assertEquals(TEST_PLAYBACK_ID, claims.getSubject());
        assertTrue(claims.getAudience().contains("t"));
    }

    @Test
    @DisplayName("Should generate a valid storyboard token")
    void generateStoryboardToken_ShouldReturnTokenWithAudienceS() {
        String token = muxTokenService.generateStoryboardToken(TEST_PLAYBACK_ID);

        assertNotNull(token);

        Claims claims = Jwts.parser()
                .verifyWith(publicKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        assertEquals(TEST_PLAYBACK_ID, claims.getSubject());
        assertTrue(claims.getAudience().contains("s"));
    }

    @Test
    @DisplayName("Should include kid in JWT header")
    void generatePlaybackToken_ShouldIncludeKidInHeader() {
        String token = muxTokenService.generatePlaybackToken(TEST_PLAYBACK_ID);

        // Parse without verification to check header
        String[] parts = token.split("\\.");
        String headerJson = new String(Base64.getUrlDecoder().decode(parts[0]));
        assertTrue(headerJson.contains(TEST_TOKEN_ID));
    }

    @Test
    @DisplayName("Should report as configured when keys are set")
    void isConfigured_ShouldReturnTrue_WhenKeysAreSet() {
        assertTrue(muxTokenService.isConfigured());
    }

    @Test
    @DisplayName("Should report as not configured when keys are missing")
    void isConfigured_ShouldReturnFalse_WhenKeysAreMissing() {
        MuxProperties emptyProps = new MuxProperties();
        MuxTokenService unconfiguredService = new MuxTokenService(emptyProps);
        assertFalse(unconfiguredService.isConfigured());
    }

    @Test
    @DisplayName("Should throw when generating token without configuration")
    void generatePlaybackToken_ShouldThrow_WhenNotConfigured() {
        MuxProperties emptyProps = new MuxProperties();
        MuxTokenService unconfiguredService = new MuxTokenService(emptyProps);

        assertThrows(IllegalStateException.class, () ->
                unconfiguredService.generatePlaybackToken(TEST_PLAYBACK_ID));
    }

    @Test
    @DisplayName("Token expiration should match configured seconds")
    void generatePlaybackToken_ShouldRespectExpiry() {
        String token = muxTokenService.generatePlaybackToken(TEST_PLAYBACK_ID);

        Claims claims = Jwts.parser()
                .verifyWith(publicKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        long diffSeconds = (claims.getExpiration().getTime() - claims.getIssuedAt().getTime()) / 1000;
        assertEquals(3600, diffSeconds, 5); // Allow 5 seconds tolerance
    }
}
