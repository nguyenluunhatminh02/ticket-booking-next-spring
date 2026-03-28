package com.minh.ticket_booking.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RenameDeviceRequest {
    @NotBlank(message = "Device name is required")
    @Size(max = 255)
    private String deviceName;
}
