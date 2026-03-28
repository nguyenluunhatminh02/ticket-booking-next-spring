package com.minh.ticket_booking.auth.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Login request")
public class LoginRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    @Schema(description = "User email address", example = "user@example.com")
    private String email;

    @NotBlank(message = "Password is required")
    @Schema(description = "User password", example = "SecurePassword123!")
    private String password;

    @Schema(description = "Device identifier", example = "device-abc-123")
    private String deviceId;

    @Schema(description = "Device name", example = "Chrome on Windows 11")
    private String deviceName;

    @Schema(description = "Device type", example = "WEB")
    private String deviceType;

    @Schema(description = "Extend session duration", example = "false")
    @Builder.Default
    private Boolean rememberMe = false;
}
