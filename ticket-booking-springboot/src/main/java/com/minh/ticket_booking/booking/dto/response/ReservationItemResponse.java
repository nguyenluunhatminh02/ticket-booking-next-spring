package com.minh.ticket_booking.booking.dto.response;

import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReservationItemResponse {
    private UUID id;
    private String tierName;
    private String section;
    private String rowName;
    private String seatNumber;
    private String seatLabel;
    private BigDecimal priceAtBooking;
}
