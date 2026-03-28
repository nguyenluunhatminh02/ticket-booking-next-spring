package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.ResaleStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ResaleListingResponse {
    private UUID id;
    private UUID eventId;
    private String eventName;
    private String eventCoverImageUrl;
    private Instant eventDate;
    private String venueName;

    // Ticket info
    private String tierName;
    private String seatLabel;

    // Pricing
    private BigDecimal askingPrice;
    private BigDecimal originalPrice;
    private String currency;
    private BigDecimal platformFeePercent;
    private BigDecimal platformFeeAmount;
    private BigDecimal sellerPayout;

    // Seller info (limited)
    private UUID sellerId;
    private String sellerName;

    // Buyer info (only visible to involved parties)
    private UUID buyerId;

    // Status
    private ResaleStatus status;
    private Instant lockExpiresAt;
    private Instant soldAt;
    private Instant createdAt;

    // New ticket code (only for completed sales, for the buyer)
    private String newTicketCode;
}
