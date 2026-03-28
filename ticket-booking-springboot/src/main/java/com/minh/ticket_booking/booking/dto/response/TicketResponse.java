package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TicketResponse {
    private UUID id;
    private String ticketCode;
    private UUID eventId;
    private String eventName;
    private String eventCoverImageUrl;
    private Instant eventDate;
    private String venueName;
    private String venueAddress;
    private String eventMode;
    private boolean hasLivestream;
    private String tierName;
    private String seatLabel;
    private BigDecimal price;
    private String currency;
    private TicketStatus status;
    private String qrCodeData;
    private Instant issuedAt;
    private Instant usedAt;
    private Instant expiresAt;
}
