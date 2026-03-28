package com.minh.ticket_booking.booking.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

/**
 * Time-based One-Time Password (TOTP) service for dynamic QR check-in.
 *
 * Each ticket has a secret key. The QR code data changes every 30 seconds
 * based on the TOTP algorithm (RFC 6238), making tickets impossible to
 * screenshot and share.
 *
 * The TOTP code is generated from:
 * - The ticket's unique secret key
 * - The current time window (30-second intervals)
 *
 * Verification accepts the current window and ±1 window (drift tolerance)
 * to account for clock skew and scan delay.
 */
@Slf4j
@Service
public class TotpService {

    private static final int TIME_STEP_SECONDS = 30;
    private static final int CODE_DIGITS = 8;
    private static final int DRIFT_WINDOWS = 1; // Accept ±1 window
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Generate a random secret key for a ticket.
     * This is stored with the ticket and used to generate TOTP codes.
     */
    public String generateSecret() {
        byte[] secret = new byte[32]; // 256-bit key
        SECURE_RANDOM.nextBytes(secret);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
    }

    /**
     * Generate the current TOTP code for a ticket.
     * This changes every 30 seconds.
     *
     * @param secret the ticket's secret key (Base64 URL-safe encoded)
     * @return the current TOTP code as a zero-padded string
     */
    public String generateCode(String secret) {
        long timeWindow = getCurrentTimeWindow();
        return generateCodeForWindow(secret, timeWindow);
    }

    /**
     * Generate the dynamic QR data string containing TOTP.
     * Format: TOTP:{ticketCode}:{totpCode}:{timestamp}
     *
     * @param ticketCode the ticket code (e.g., TKT-ABCD1234)
     * @param secret the ticket's TOTP secret
     * @return formatted QR data string
     */
    public String generateDynamicQrData(String ticketCode, String secret) {
        String totpCode = generateCode(secret);
        long timestamp = Instant.now().getEpochSecond();
        return "TOTP:" + ticketCode + ":" + totpCode + ":" + timestamp;
    }

    /**
     * Verify a TOTP code against a ticket's secret.
     * Accepts current window ± drift tolerance for clock skew.
     *
     * @param secret the ticket's secret key
     * @param code the code to verify
     * @return true if the code is valid within the drift window
     */
    public boolean verifyCode(String secret, String code) {
        long currentWindow = getCurrentTimeWindow();

        for (int i = -DRIFT_WINDOWS; i <= DRIFT_WINDOWS; i++) {
            String expected = generateCodeForWindow(secret, currentWindow + i);
            if (MessageDigest.isEqual(expected.getBytes(), code.getBytes())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Parse TOTP QR data and extract components.
     * Format: TOTP:{ticketCode}:{totpCode}:{timestamp}
     *
     * @param qrData the scanned QR data
     * @return parsed components or null if invalid format
     */
    public TotpQrData parseQrData(String qrData) {
        if (qrData == null || !qrData.startsWith("TOTP:")) {
            return null;
        }

        String[] parts = qrData.split(":");
        if (parts.length != 4) {
            return null;
        }

        try {
            return new TotpQrData(parts[1], parts[2], Long.parseLong(parts[3]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Get seconds remaining in the current TOTP window.
     * Useful for frontend countdown display.
     */
    public int getSecondsRemaining() {
        return TIME_STEP_SECONDS - (int) (Instant.now().getEpochSecond() % TIME_STEP_SECONDS);
    }

    // === Internal TOTP calculation (RFC 6238 / RFC 4226) ===

    private String generateCodeForWindow(String secretBase64, long timeWindow) {
        try {
            byte[] secret = Base64.getUrlDecoder().decode(secretBase64);
            byte[] timeBytes = ByteBuffer.allocate(8).putLong(timeWindow).array();

            Mac hmac = Mac.getInstance(HMAC_ALGORITHM);
            hmac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            byte[] hash = hmac.doFinal(timeBytes);

            // Dynamic truncation (RFC 4226 section 5.4)
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);

            int otp = binary % (int) Math.pow(10, CODE_DIGITS);
            return String.format("%0" + CODE_DIGITS + "d", otp);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            log.error("TOTP generation failed: {}", e.getMessage());
            throw new RuntimeException("TOTP generation failed", e);
        }
    }

    private long getCurrentTimeWindow() {
        return Instant.now().getEpochSecond() / TIME_STEP_SECONDS;
    }

    /**
     * Parsed TOTP QR data components.
     */
    public record TotpQrData(String ticketCode, String totpCode, long timestamp) {
    }
}
