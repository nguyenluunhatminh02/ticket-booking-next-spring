package com.minh.ticket_booking.auth.controller;

import com.minh.ticket_booking.auth.config.swagger.CommonApiResponses.*;
import com.minh.ticket_booking.auth.dto.request.*;
import com.minh.ticket_booking.auth.dto.response.*;
import com.minh.ticket_booking.auth.security.JwtTokenProvider;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.auth.service.AuditLogService;
import com.minh.ticket_booking.auth.service.AuthenticationService;
import com.minh.ticket_booking.auth.service.LoginAttemptService;
import com.minh.ticket_booking.auth.service.PasswordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "User authentication, registration, and password management endpoints")
public class AuthController {

    private final AuthenticationService authenticationService;
    private final PasswordService passwordService;
    private final LoginAttemptService loginAttemptService;
    private final AuditLogService auditLogService;
    private final JwtTokenProvider jwtTokenProvider;

    @PostMapping("/login")
    @Operation(summary = "User Login",
        description = "Authenticate user with email and password. Returns JWT tokens or MFA challenge.")
    @LoginResponses
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
        description = "Login successful - returns JWT tokens or MFA challenge",
        content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = AuthResponse.class),
            examples = {
                @ExampleObject(name = "Success",
                    value = "{\"accessToken\":\"eyJ...\",\"refreshToken\":\"eyJ...\",\"tokenType\":\"Bearer\",\"expiresIn\":900,\"user\":{\"id\":\"550e8400-e29b-41d4-a716-446655440000\",\"email\":\"user@example.com\",\"firstName\":\"John\",\"lastName\":\"Doe\",\"roles\":[\"ROLE_USER\"],\"mfaEnabled\":false}}"),
                @ExampleObject(name = "MFA Required",
                    value = "{\"mfaRequired\":true,\"mfaToken\":\"eyJ...\"}")
            }))
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        log.debug("Login attempt for email: {}", request.getEmail());
        AuthResponse response = authenticationService.login(request, httpRequest);
        return ResponseEntity.ok(ApiResponse.success("Login successful", response));
    }

    @PostMapping("/register")
    @Operation(summary = "User Registration",
        description = "Register a new user account. A verification email will be sent.")
    @PublicEndpoint
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Registration successful")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email already exists",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request) {
        log.debug("Registration attempt for email: {}", request.getEmail());
        AuthResponse response = authenticationService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Registration successful. Please check your email to verify your account.", response));
    }

    @PostMapping("/verify-mfa")
    @Operation(summary = "Verify MFA Code",
        description = "Complete MFA verification after login using TOTP code from authenticator app")
    @MfaResponses
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "MFA verification successful",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = AuthResponse.class)))
    public ResponseEntity<ApiResponse<AuthResponse>> verifyMfa(
            @Valid @RequestBody MfaVerifyRequest request, HttpServletRequest httpRequest) {
        log.info("MFA verification attempt");
        AuthResponse response = authenticationService.verifyMfa(request, httpRequest);
        return ResponseEntity.ok(ApiResponse.success("MFA verification successful", response));
    }

    @PostMapping("/refresh-token")
    @Operation(summary = "Refresh Access Token",
        description = "Get new access token using a valid refresh token. Rotates refresh token.")
    @AuthenticatedEndpoint
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Token refresh successful",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = AuthResponse.class)))
    public ResponseEntity<ApiResponse<AuthResponse>> refreshToken(
            @Valid @RequestBody RefreshTokenRequest request) {
        log.debug("Token refresh request");
        AuthResponse response = authenticationService.refreshToken(request);
        return ResponseEntity.ok(ApiResponse.success("Token refreshed", response));
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout", description = "Logout from current device. Invalidates token and session.",
        security = @SecurityRequirement(name = "Bearer Authentication"))
    @AuthenticatedEndpoint
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Logout successful")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestHeader("Authorization") String authHeader,
            @RequestHeader(value = "X-Device-Id", required = false) String deviceId) {
        String token = authHeader.replace("Bearer ", "");
        if (deviceId == null) deviceId = jwtTokenProvider.getDeviceIdFromToken(token);
        authenticationService.logout(token, deviceId);
        return ResponseEntity.ok(ApiResponse.success("Logged out successfully"));
    }

    @PostMapping("/logout-all")
    @Operation(summary = "Logout All Devices", description = "Logout from all devices. Invalidates all tokens.",
        security = @SecurityRequirement(name = "Bearer Authentication"))
    @AuthenticatedEndpoint
    public ResponseEntity<ApiResponse<Void>> logoutAll(
            @RequestHeader("Authorization") String authHeader,
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        String token = authHeader.replace("Bearer ", "");
        authenticationService.logoutAllDevices(userPrincipal.getId(), token);
        return ResponseEntity.ok(ApiResponse.success("Logged out from all devices"));
    }

    @GetMapping("/verify-email")
    @Operation(summary = "Verify Email", description = "Verify email address using token sent via email")
    @PublicEndpoint
    public ResponseEntity<ApiResponse<Void>> verifyEmail(@RequestParam String token) {
        authenticationService.verifyEmail(token);
        return ResponseEntity.ok(ApiResponse.success("Email verified successfully"));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Forgot Password", description = "Request password reset email. Always returns success for security.")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        log.debug("Password reset requested for email: {}", request.getEmail());
        passwordService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.success("If the email exists, a password reset link has been sent"));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Reset Password", description = "Reset password using token from email")
    @PublicEndpoint
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        passwordService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Password reset successfully"));
    }

    @PostMapping("/change-password")
    @Operation(summary = "Change Password",
        description = "Change password for authenticated user. Can logout from all other devices.",
        security = @SecurityRequirement(name = "Bearer Authentication"))
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestHeader(value = "X-Device-Id", required = false) String deviceId,
            @Valid @RequestBody ChangePasswordRequest request) {
        passwordService.changePassword(userPrincipal.getId(), request, deviceId);
        return ResponseEntity.ok(ApiResponse.success("Password changed successfully"));
    }

    @PostMapping("/resend-verification")
    @Operation(summary = "Resend Verification Email",
        description = "Resend email verification link. Rate limited to once per 60 seconds.")
    public ResponseEntity<ApiResponse<Void>> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request) {
        log.debug("Resend verification requested for: {}", request.getEmail());
        authenticationService.resendVerificationEmail(request);
        return ResponseEntity.ok(ApiResponse.success("If the email exists and is not verified, a verification link has been sent"));
    }

    @GetMapping("/login-history")
    @Operation(summary = "Get Login History", description = "Get paginated login history (last 90 days)",
        security = @SecurityRequirement(name = "Bearer Authentication"))
    @AuthenticatedEndpoint
    public ResponseEntity<ApiResponse<Page<LoginHistoryResponse>>> getLoginHistory(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Instant since = Instant.now().minus(90, ChronoUnit.DAYS);
        Page<LoginHistoryResponse> history = loginAttemptService.getLoginHistory(
                userPrincipal.getId(), since, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "attemptedAt")));
        return ResponseEntity.ok(ApiResponse.success(history));
    }

    @GetMapping("/security-events")
    @Operation(summary = "Get Security Events", description = "Get paginated audit log",
        security = @SecurityRequirement(name = "Bearer Authentication"))
    @AuthenticatedEndpoint
    public ResponseEntity<ApiResponse<Page<SecurityEventResponse>>> getSecurityEvents(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<SecurityEventResponse> events = auditLogService.getSecurityEvents(
                userPrincipal.getId(), PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return ResponseEntity.ok(ApiResponse.success(events));
    }
}
