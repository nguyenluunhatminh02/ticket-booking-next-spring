package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.SeatStatus;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SeatResponse {
    private UUID id;
    private String section;
    private String rowName;
    private String seatNumber;
    private SeatStatus status;
    private BigDecimal price;
    private String seatLabel;
    private UUID tierId;
    private String tierName;
}
