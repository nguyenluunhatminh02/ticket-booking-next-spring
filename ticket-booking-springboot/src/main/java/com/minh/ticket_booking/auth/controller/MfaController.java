package com.minh.ticket_booking.auth.controller;

import com.minh.ticket_booking.auth.config.swagger.CommonApiResponses.*;
import com.minh.ticket_booking.auth.dto.request.MfaSetupConfirmRequest;
import com.minh.ticket_booking.auth.dto.response.ApiResponse;
import com.minh.ticket_booking.auth.dto.response.MfaSetupResponse;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.auth.service.MfaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/mfa")
@RequiredArgsConstructor
@Tag(name = "MFA", description = "Multi-Factor Authentication (TOTP-based 2FA) management endpoints")
@SecurityRequirement(name = "Bearer Authentication")
public class MfaController {

    private final MfaService mfaService;

    @PostMapping("/setup")
    @Operation(summary = "Initialize MFA Setup",
        description = "Start MFA setup. Returns secret key, QR code, and backup codes.")
    @AuthenticatedEndpoint
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
        description = "MFA setup initialized",
        content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = MfaSetupResponse.class),
            examples = @ExampleObject(
                value = "{\"secret\":\"JBSWY3DPEHPK3PXP\",\"qrCodeImage\":\"data:image/png;base64,...\",\"manualEntryKey\":\"JBSWY3DPEHPK3PXP\",\"backupCodes\":[\"A1B2C3D4\",\"E5F6G7H8\"]}")))
    public ResponseEntity<ApiResponse<MfaSetupResponse>> setupMfa(
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        log.info("MFA setup initiated for user: {}", userPrincipal.getEmail());
        MfaSetupResponse response = mfaService.setupMfa(userPrincipal.getId());
        return ResponseEntity.ok(ApiResponse.success("MFA setup initialized", response));
    }

    @PostMapping("/setup/confirm")
    @Operation(summary = "Confirm MFA Setup",
        description = "Complete MFA setup by verifying TOTP code from authenticator app.")
    @AuthenticatedEndpoint
    public ResponseEntity<ApiResponse<Void>> confirmMfaSetup(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @Valid @RequestBody MfaSetupConfirmRequest request) {
        log.info("MFA setup confirmation for user: {}", userPrincipal.getEmail());
        mfaService.confirmMfaSetup(userPrincipal.getId(), request.getSecret(), request.getTotpCode());
        return ResponseEntity.ok(ApiResponse.success("MFA enabled successfully"));
    }

    @DeleteMapping("/disable")
    @Operation(summary = "Disable MFA", description = "Disable MFA. Requires current TOTP code.")
    @AuthenticatedEndpoint
    public ResponseEntity<ApiResponse<Void>> disableMfa(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestParam String totpCode) {
        log.info("MFA disable request for user: {}", userPrincipal.getEmail());
        mfaService.disableMfa(userPrincipal.getId(), totpCode);
        return ResponseEntity.ok(ApiResponse.success("MFA disabled successfully"));
    }

    @GetMapping("/status")
    @Operation(summary = "Get MFA Status", description = "Check if MFA is enabled")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
        description = "MFA status retrieved",
        content = @Content(mediaType = "application/json",
            examples = {
                @ExampleObject(name = "Enabled", value = "{\"success\":true,\"data\":true}"),
                @ExampleObject(name = "Disabled", value = "{\"success\":true,\"data\":false}")}))
    public ResponseEntity<ApiResponse<Boolean>> getMfaStatus(
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        boolean enabled = mfaService.isMfaEnabled(userPrincipal.getId());
        return ResponseEntity.ok(ApiResponse.success(enabled));
    }

    @PostMapping("/verify")
    @Operation(summary = "Verify TOTP Code", description = "Verify a TOTP code for the current user")
    @AuthenticatedEndpoint
    public ResponseEntity<ApiResponse<Boolean>> verifyTotp(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestParam String totpCode) {
        log.info("TOTP verification for user: {}", userPrincipal.getEmail());
        boolean valid = mfaService.verifyTotp(userPrincipal.getId(), totpCode);
        return ResponseEntity.ok(ApiResponse.success(valid));
    }

    @PostMapping("/backup-codes/regenerate")
    @Operation(summary = "Regenerate Backup Codes",
        description = "Regenerate backup codes. Requires TOTP code. Old codes invalidated.")
    @AuthenticatedEndpoint
    public ResponseEntity<ApiResponse<String[]>> regenerateBackupCodes(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestParam String totpCode) {
        log.info("Backup codes regeneration for user: {}", userPrincipal.getEmail());
        String[] codes = mfaService.regenerateBackupCodes(userPrincipal.getId(), totpCode);
        return ResponseEntity.ok(ApiResponse.success("Backup codes regenerated. Store them securely!", codes));
    }

    @GetMapping("/backup-codes/count")
    @Operation(summary = "Get Remaining Backup Codes Count")
    public ResponseEntity<ApiResponse<Integer>> getBackupCodeCount(
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        int count = mfaService.getRemainingBackupCodeCount(userPrincipal.getId());
        return ResponseEntity.ok(ApiResponse.success(count));
    }
}
