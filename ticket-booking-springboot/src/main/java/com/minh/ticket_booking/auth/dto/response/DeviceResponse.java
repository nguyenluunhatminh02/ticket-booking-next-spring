package com.minh.ticket_booking.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DeviceResponse {
    private String id;
    private String deviceId;
    private String deviceName;
    private String deviceType;
    private String browser;
    private String operatingSystem;
    private String ipAddress;
    private String location;
    private boolean currentDevice;
    private boolean trusted;
    private Instant lastActiveAt;
    private Instant createdAt;
}
