package com.minh.ticket_booking.booking.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ApplyCouponRequest {

    @NotNull(message = "Reservation ID is required")
    private UUID reservationId;

    @NotBlank(message = "Coupon code is required")
    private String couponCode;
}
