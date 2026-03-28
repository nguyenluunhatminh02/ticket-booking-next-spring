package com.minh.ticket_booking.booking.dto.request;

import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class InitiatePaymentRequest {
    @NotNull private UUID reservationId;
    @NotNull private PaymentProvider provider;
}
