package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.booking.config.MuxProperties;
import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPrivateCrtKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

/**
 * Service for generating signed Mux playback tokens.
 * 
 * Mux Signed URLs use JWT tokens signed with an RSA private key.
 * The token contains:
 *   - sub: the playback ID
 *   - aud: "v" (for video playback)
 *   - exp: expiration timestamp
 *   - kid: the signing key ID (in JWT header)
 */
@Slf4j
@Service
public class MuxTokenService {

    private final MuxProperties muxProperties;
    private final PrivateKey signingKey;

    public MuxTokenService(MuxProperties muxProperties) {
        this.muxProperties = muxProperties;
        log.info("MuxTokenService init: tokenId={}, privateKey length={}, accessTokenId={}, secretKey length={}",
                muxProperties.getTokenId(),
                muxProperties.getPrivateKey() != null ? muxProperties.getPrivateKey().length() : "null",
                muxProperties.getAccessTokenId(),
                muxProperties.getSecretKey() != null ? muxProperties.getSecretKey().length() : "null");
        this.signingKey = loadPrivateKey(muxProperties.getPrivateKey());
        if (this.signingKey != null) {
            log.info("Mux signing key loaded successfully (kid={})", muxProperties.getTokenId());
        } else {
            log.warn("Mux signing key not configured — signed playback disabled");
        }
    }

    /**
     * Generate a signed playback token for a given Mux playback ID.
     * 
     * @param playbackId The Mux playback ID
     * @return JWT token string for use with Mux Player
     */
    public String generatePlaybackToken(String playbackId) {
        if (signingKey == null || muxProperties.getTokenId() == null) {
            throw new IllegalStateException("Mux signing key not configured");
        }

        try {
            Instant now = Instant.now();
            Instant expiry = now.plusSeconds(muxProperties.getPlaybackTokenExpirySeconds());

            return Jwts.builder()
                    .header()
                        .add("kid", muxProperties.getTokenId())
                        .and()
                    .id(UUID.randomUUID().toString())
                    .subject(playbackId)
                    .audience().add("v").and()
                    .issuedAt(Date.from(now))
                    .expiration(Date.from(expiry))
                    .signWith(signingKey, Jwts.SIG.RS256)
                    .compact();
        } catch (Exception e) {
            log.error("Failed to generate playback token for {}: {} ({})", playbackId, e.getMessage(), e.getClass().getName(), e);
            throw new RuntimeException("Failed to generate Mux playback token", e);
        }
    }

    /**
     * Generate a thumbnail token for a Mux playback ID.
     */
    public String generateThumbnailToken(String playbackId) {
        if (signingKey == null || muxProperties.getTokenId() == null) {
            throw new IllegalStateException("Mux signing key not configured");
        }

        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(muxProperties.getPlaybackTokenExpirySeconds());

        return Jwts.builder()
                .header()
                    .add("kid", muxProperties.getTokenId())
                    .and()
                .id(UUID.randomUUID().toString())
                .subject(playbackId)
                .audience().add("t").and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey, Jwts.SIG.RS256)
                .compact();
    }

    /**
     * Generate a storyboard token for a Mux playback ID.
     */
    public String generateStoryboardToken(String playbackId) {
        if (signingKey == null || muxProperties.getTokenId() == null) {
            throw new IllegalStateException("Mux signing key not configured");
        }

        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(muxProperties.getPlaybackTokenExpirySeconds());

        return Jwts.builder()
                .header()
                    .add("kid", muxProperties.getTokenId())
                    .and()
                .id(UUID.randomUUID().toString())
                .subject(playbackId)
                .audience().add("s").and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey, Jwts.SIG.RS256)
                .compact();
    }

    public boolean isConfigured() {
        return signingKey != null && muxProperties.getTokenId() != null
                && !muxProperties.getTokenId().isEmpty();
    }

    private PrivateKey loadPrivateKey(String base64Key) {
        if (base64Key == null || base64Key.isEmpty()) {
            return null;
        }
        try {
            // The key is base64-encoded PEM content
            byte[] decoded = Base64.getDecoder().decode(base64Key);
            String pem = new String(decoded);

            // Strip PEM headers/footers
            String keyContent = pem
                    .replace("-----BEGIN RSA PRIVATE KEY-----", "")
                    .replace("-----END RSA PRIVATE KEY-----", "")
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");

            byte[] keyBytes = Base64.getDecoder().decode(keyContent);

            // Try PKCS8 format first, then PKCS1
            try {
                PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(keyBytes);
                KeyFactory kf = KeyFactory.getInstance("RSA");
                return kf.generatePrivate(spec);
            } catch (Exception e) {
                // PKCS1 format — need to convert
                return loadPkcs1PrivateKey(keyBytes);
            }
        } catch (Exception e) {
            log.error("Failed to load Mux private key: {} (class: {})", e.getMessage(), e.getClass().getName(), e);
            return null;
        }
    }

    /**
     * Load a PKCS#1 formatted RSA private key by parsing the ASN.1 DER structure
     * and extracting RSA key components directly.
     * 
     * PKCS#1 RSAPrivateKey ::= SEQUENCE {
     *   version           INTEGER,
     *   modulus           INTEGER,  -- n
     *   publicExponent    INTEGER,  -- e
     *   privateExponent   INTEGER,  -- d
     *   prime1            INTEGER,  -- p
     *   prime2            INTEGER,  -- q
     *   exponent1         INTEGER,  -- d mod (p-1)
     *   exponent2         INTEGER,  -- d mod (q-1)
     *   coefficient       INTEGER   -- (inverse of q) mod p
     * }
     */
    private PrivateKey loadPkcs1PrivateKey(byte[] pkcs1Bytes) {
        try {
            int[] offset = {0};

            // Parse outer SEQUENCE
            expectTag(pkcs1Bytes, offset, 0x30);
            readLength(pkcs1Bytes, offset);

            // Parse 9 INTEGERs
            BigInteger version = readInteger(pkcs1Bytes, offset);
            BigInteger modulus = readInteger(pkcs1Bytes, offset);
            BigInteger publicExponent = readInteger(pkcs1Bytes, offset);
            BigInteger privateExponent = readInteger(pkcs1Bytes, offset);
            BigInteger prime1 = readInteger(pkcs1Bytes, offset);
            BigInteger prime2 = readInteger(pkcs1Bytes, offset);
            BigInteger exponent1 = readInteger(pkcs1Bytes, offset);
            BigInteger exponent2 = readInteger(pkcs1Bytes, offset);
            BigInteger coefficient = readInteger(pkcs1Bytes, offset);

            log.debug("PKCS#1 key parsed: modulus bits={}, version={}", modulus.bitLength(), version);

            RSAPrivateCrtKeySpec spec = new RSAPrivateCrtKeySpec(
                    modulus, publicExponent, privateExponent,
                    prime1, prime2, exponent1, exponent2, coefficient);

            KeyFactory kf = KeyFactory.getInstance("RSA");
            return kf.generatePrivate(spec);
        } catch (Exception e) {
            log.error("Failed to parse PKCS#1 key: {} ({})", e.getMessage(), e.getClass().getName(), e);
            return null;
        }
    }

    private void expectTag(byte[] data, int[] offset, int expectedTag) {
        int tag = data[offset[0]] & 0xFF;
        if (tag != expectedTag) {
            throw new IllegalArgumentException(
                    String.format("Expected ASN.1 tag 0x%02X but got 0x%02X at offset %d", expectedTag, tag, offset[0]));
        }
        offset[0]++;
    }

    private int readLength(byte[] data, int[] offset) {
        int first = data[offset[0]++] & 0xFF;
        if (first < 128) {
            return first;
        }
        int numBytes = first & 0x7F;
        int length = 0;
        for (int i = 0; i < numBytes; i++) {
            length = (length << 8) | (data[offset[0]++] & 0xFF);
        }
        return length;
    }

    private BigInteger readInteger(byte[] data, int[] offset) {
        expectTag(data, offset, 0x02);
        int length = readLength(data, offset);
        byte[] value = new byte[length];
        System.arraycopy(data, offset[0], value, 0, length);
        offset[0] += length;
        return new BigInteger(value);
    }
}
