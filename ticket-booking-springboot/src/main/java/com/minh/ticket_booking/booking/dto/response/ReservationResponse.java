package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReservationResponse {
    private UUID id;
    private UUID eventId;
    private String eventName;
    private ReservationStatus status;
    private BigDecimal totalAmount;
    private BigDecimal discountAmount;
    private BigDecimal finalAmount;
    private String couponCode;
    private String currency;
    private Integer ticketCount;
    private Instant expiresAt;
    private Instant confirmedAt;
    private Instant cancelledAt;
    private List<ReservationItemResponse> items;
    private Instant createdAt;
}
