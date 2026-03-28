package com.minh.ticket_booking.auth.controller;

import com.minh.ticket_booking.auth.config.swagger.CommonApiResponses.*;
import com.minh.ticket_booking.auth.dto.request.RenameDeviceRequest;
import com.minh.ticket_booking.auth.dto.response.ActiveSessionsResponse;
import com.minh.ticket_booking.auth.dto.response.ApiResponse;
import com.minh.ticket_booking.auth.dto.response.DeviceResponse;
import com.minh.ticket_booking.auth.entity.UserDevice;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.service.DeviceService;
import com.minh.ticket_booking.auth.service.TokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/v1/devices")
@RequiredArgsConstructor
@Tag(name = "Devices", description = "Multi-device session management endpoints")
@SecurityRequirement(name = "Bearer Authentication")
public class DeviceController {

    private final DeviceService deviceService;
    private final TokenService tokenService;
    private final SecurityProperties securityProperties;

    @GetMapping
    @Operation(summary = "List All Devices", description = "Get all active devices/sessions")
    public ResponseEntity<ApiResponse<List<DeviceResponse>>> getDevices(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestHeader(value = "X-Device-Id", required = false) String currentDeviceId) {
        List<UserDevice> devices = deviceService.getActiveDevices(userPrincipal.getId());
        List<DeviceResponse> response = devices.stream()
                .map(device -> mapToDeviceResponse(device, currentDeviceId))
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{deviceId}")
    @Operation(summary = "Remove Device", description = "Remove device and invalidate its session")
    public ResponseEntity<ApiResponse<Void>> removeDevice(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PathVariable String deviceId) {
        log.info("Removing device {} for user: {}", deviceId, userPrincipal.getEmail());
        deviceService.deactivateDevice(userPrincipal.getId(), deviceId);
        return ResponseEntity.ok(ApiResponse.success("Device removed successfully"));
    }

    @DeleteMapping("/others")
    @Operation(summary = "Remove All Other Devices", description = "Remove all devices except the current one")
    @AuthenticatedEndpoint
    public ResponseEntity<ApiResponse<Void>> removeOtherDevices(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestHeader("X-Device-Id") String currentDeviceId) {
        log.info("Removing all other devices for user: {}", userPrincipal.getEmail());
        deviceService.deactivateOtherDevices(userPrincipal.getId(), currentDeviceId);
        return ResponseEntity.ok(ApiResponse.success("All other devices removed"));
    }

    @PostMapping("/{deviceId}/trust")
    @Operation(summary = "Trust Device", description = "Trusted devices skip MFA on login")
    public ResponseEntity<ApiResponse<Void>> trustDevice(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PathVariable String deviceId) {
        deviceService.trustDevice(userPrincipal.getId(), deviceId);
        return ResponseEntity.ok(ApiResponse.success("Device marked as trusted"));
    }

    @DeleteMapping("/{deviceId}/trust")
    @Operation(summary = "Untrust Device", description = "Remove trust — MFA required again")
    public ResponseEntity<ApiResponse<Void>> untrustDevice(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PathVariable String deviceId) {
        deviceService.untrustDevice(userPrincipal.getId(), deviceId);
        return ResponseEntity.ok(ApiResponse.success("Device trust removed"));
    }

    @PutMapping("/{deviceId}/name")
    @Operation(summary = "Rename Device", description = "Change display name of a device")
    public ResponseEntity<ApiResponse<Void>> renameDevice(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PathVariable String deviceId,
            @Valid @RequestBody RenameDeviceRequest request) {
        deviceService.renameDevice(userPrincipal.getId(), deviceId, request.getDeviceName());
        return ResponseEntity.ok(ApiResponse.success("Device renamed successfully"));
    }

    @GetMapping("/sessions")
    @Operation(summary = "Get Active Sessions Summary")
    public ResponseEntity<ApiResponse<ActiveSessionsResponse>> getActiveSessions(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @RequestHeader(value = "X-Device-Id", required = false) String currentDeviceId) {
        int count = deviceService.getActiveSessionCount(userPrincipal.getId());
        ActiveSessionsResponse response = ActiveSessionsResponse.builder()
                .activeSessions(count).maxSessions(securityProperties.getMaxDevicesPerUser()).currentDeviceId(currentDeviceId).build();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    private DeviceResponse mapToDeviceResponse(UserDevice device, String currentDeviceId) {
        return DeviceResponse.builder()
                .id(device.getId().toString()).deviceId(device.getDeviceId())
                .deviceName(device.getDeviceName()).deviceType(device.getDeviceType())
                .browser(device.getBrowser()).operatingSystem(device.getOperatingSystem())
                .ipAddress(device.getIpAddress()).location(device.getLocation())
                .currentDevice(device.getDeviceId().equals(currentDeviceId))
                .trusted(device.isTrusted()).lastActiveAt(device.getLastActiveAt())
                .createdAt(device.getCreatedAt()).build();
    }
}
