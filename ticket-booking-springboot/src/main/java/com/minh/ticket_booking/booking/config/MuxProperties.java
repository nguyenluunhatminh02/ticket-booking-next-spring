package com.minh.ticket_booking.booking.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "mux")
public class MuxProperties {

    /**
     * Mux signing key ID (used as 'kid' in JWT header).
     * Maps to env: MUX_SIGNING_KEY_ID
     */
    private String tokenId;

    /**
     * Base64-encoded RSA private key for signing Mux playback tokens.
     * Maps to env: MUX_SIGNING_PRIVATE_KEY
     */
    private String privateKey;

    /**
     * Mux API Access Token ID (for REST API calls).
     * Maps to env: MUX_ACCESS_TOKEN_ID
     */
    private String accessTokenId;

    /**
     * Mux API Secret Key (for REST API calls).
     * Maps to env: MUX_SECRET_KEY
     */
    private String secretKey;

    /**
     * Token expiry in seconds (default 2 hours).
     */
    private int playbackTokenExpirySeconds = 7200;

    /**
     * Check if Mux API credentials are configured.
     */
    public boolean isApiConfigured() {
        return accessTokenId != null && !accessTokenId.isEmpty()
                && secretKey != null && !secretKey.isEmpty();
    }
}
