package com.minh.ticket_booking.booking.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CheckInRequest {
    @NotBlank(message = "Ticket code or QR data is required")
    private String ticketCode;

    private Double latitude;
    private Double longitude;
    private String deviceInfo;
}
