package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.dto.response.MfaSetupResponse;
import com.minh.ticket_booking.auth.entity.MfaSecret;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.MfaException;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.repository.MfaSecretRepository;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.warrenstrange.googleauth.GoogleAuthenticator;
import com.warrenstrange.googleauth.GoogleAuthenticatorKey;
import com.warrenstrange.googleauth.GoogleAuthenticatorQRGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MfaService {

    private final MfaSecretRepository mfaSecretRepository;
    private final UserRepository userRepository;
    private final GoogleAuthenticator googleAuthenticator;
    private final AuditLogService auditLogService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.name:Ticket Booking Auth Service}")
    private String appName;

    @Transactional
    public MfaSetupResponse setupMfa(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        if (user.isMfaEnabled()) throw MfaException.mfaAlreadyEnabled();

        GoogleAuthenticatorKey key = googleAuthenticator.createCredentials();
        String secret = key.getKey();

        String otpAuthUrl = GoogleAuthenticatorQRGenerator.getOtpAuthTotpURL(
                appName, user.getEmail(), key);

        String qrCodeImage = generateQrCodeBase64(otpAuthUrl);
        String[] backupCodes = generateBackupCodes();

        return MfaSetupResponse.builder()
                .secret(secret)
                .qrCodeImage(qrCodeImage)
                .manualEntryKey(secret)
                .backupCodes(backupCodes)
                .build();
    }

    @Transactional
    public void confirmMfaSetup(UUID userId, String secret, String totpCode) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        if (user.isMfaEnabled()) throw MfaException.mfaAlreadyEnabled();

        int code = Integer.parseInt(totpCode);
        if (!googleAuthenticator.authorize(secret, code)) throw MfaException.invalidCode();

        String[] backupCodes = generateBackupCodes();
        String hashedBackupCodes = hashAndJoinBackupCodes(backupCodes);

        MfaSecret mfaSecret = mfaSecretRepository.findByUserId(userId)
                .orElse(MfaSecret.builder().userId(userId).build());

        mfaSecret.setSecret(secret);
        mfaSecret.setEnabled(true);
        mfaSecret.setVerified(true);
        mfaSecret.setVerifiedAt(Instant.now());
        mfaSecret.setBackupCodesEncrypted(hashedBackupCodes);
        mfaSecretRepository.save(mfaSecret);

        user.setMfaEnabled(true);
        userRepository.save(user);

        auditLogService.log(userId, "MFA_ENABLED", "MFA enabled for user", null);
    }

    @Transactional
    public boolean verifyTotp(UUID userId, String totpCode) {
        MfaSecret mfaSecret = mfaSecretRepository.findByUserIdAndEnabled(userId, true)
                .orElseThrow(MfaException::mfaNotEnabled);

        try {
            int code = Integer.parseInt(totpCode);
            if (googleAuthenticator.authorize(mfaSecret.getSecret(), code)) return true;
        } catch (NumberFormatException e) {
            // May be a backup code
        }

        if (verifyAndConsumeBackupCode(mfaSecret, totpCode)) {
            auditLogService.log(userId, "MFA_BACKUP_CODE_USED",
                    "Backup code used for MFA verification", null);
            return true;
        }

        return false;
    }

    @Transactional
    public String[] regenerateBackupCodes(UUID userId, String totpCode) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        if (!user.isMfaEnabled()) throw MfaException.mfaNotEnabled();

        MfaSecret mfaSecret = mfaSecretRepository.findByUserIdAndEnabled(userId, true)
                .orElseThrow(MfaException::mfaNotEnabled);

        try {
            int code = Integer.parseInt(totpCode);
            if (!googleAuthenticator.authorize(mfaSecret.getSecret(), code)) throw MfaException.invalidCode();
        } catch (NumberFormatException e) { throw MfaException.invalidCode(); }

        String[] newCodes = generateBackupCodes();
        mfaSecret.setBackupCodesEncrypted(hashAndJoinBackupCodes(newCodes));
        mfaSecretRepository.save(mfaSecret);

        auditLogService.log(userId, "MFA_BACKUP_CODES_REGENERATED", "Backup codes regenerated", null);
        return newCodes;
    }

    @Transactional
    public void disableMfa(UUID userId, String totpCode) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        if (!user.isMfaEnabled()) throw MfaException.mfaNotEnabled();
        if (!verifyTotp(userId, totpCode)) throw MfaException.invalidCode();

        mfaSecretRepository.findByUserId(userId).ifPresent(secret -> {
            secret.setEnabled(false);
            mfaSecretRepository.save(secret);
        });

        user.setMfaEnabled(false);
        userRepository.save(user);
        auditLogService.log(userId, "MFA_DISABLED", "MFA disabled for user", null);
    }

    public boolean isMfaEnabled(UUID userId) {
        return userRepository.findById(userId).map(User::isMfaEnabled).orElse(false);
    }

    public int getRemainingBackupCodeCount(UUID userId) {
        return mfaSecretRepository.findByUserIdAndEnabled(userId, true)
                .map(mfaSecret -> {
                    String codes = mfaSecret.getBackupCodesEncrypted();
                    if (codes == null || codes.isEmpty()) return 0;
                    return codes.split("\\|\\|").length;
                }).orElse(0);
    }

    // === PRIVATE HELPERS ===
    private String generateQrCodeBase64(String otpAuthUrl) {
        try {
            QRCodeWriter qrCodeWriter = new QRCodeWriter();
            BitMatrix bitMatrix = qrCodeWriter.encode(otpAuthUrl, BarcodeFormat.QR_CODE, 250, 250);
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
            byte[] pngBytes = outputStream.toByteArray();
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(pngBytes);
        } catch (WriterException | IOException e) {
            log.error("Failed to generate QR code: {}", e.getMessage());
            return null;
        }
    }

    private String[] generateBackupCodes() {
        SecureRandom random = new SecureRandom();
        String[] codes = new String[8];
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        for (int i = 0; i < codes.length; i++) {
            StringBuilder code = new StringBuilder();
            for (int j = 0; j < 8; j++) code.append(chars.charAt(random.nextInt(chars.length())));
            codes[i] = code.toString();
        }
        return codes;
    }

    private String hashAndJoinBackupCodes(String[] codes) {
        return Arrays.stream(codes).map(passwordEncoder::encode).collect(Collectors.joining("||"));
    }

    private boolean verifyAndConsumeBackupCode(MfaSecret mfaSecret, String code) {
        String storedCodes = mfaSecret.getBackupCodesEncrypted();
        if (storedCodes == null || storedCodes.isEmpty()) return false;

        String upperCode = code.toUpperCase().trim();
        List<String> hashedCodes = new ArrayList<>(Arrays.asList(storedCodes.split("\\|\\|")));

        for (int i = 0; i < hashedCodes.size(); i++) {
            if (passwordEncoder.matches(upperCode, hashedCodes.get(i))) {
                hashedCodes.remove(i);
                mfaSecret.setBackupCodesEncrypted(String.join("||", hashedCodes));
                mfaSecretRepository.save(mfaSecret);
                return true;
            }
        }
        return false;
    }
}
