package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PaymentResponse {
    private UUID id;
    private UUID reservationId;
    private BigDecimal amount;
    private String currency;
    private String provider;
    private PaymentStatus status;
    // Stripe: clientSecret for Elements; PayPal: approvalUrl; PayOS: checkoutUrl
    private String clientSecret;
    private String approvalUrl;
    private String checkoutUrl;
    private Instant completedAt;
    private Instant createdAt;
}
