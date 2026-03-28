package com.minh.ticket_booking.booking.dto.request;

import com.minh.ticket_booking.booking.entity.enums.DiscountType;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CreateCouponRequest {

    @NotBlank(message = "Coupon code is required")
    @Size(min = 3, max = 50, message = "Code must be 3–50 characters")
    @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Code must be alphanumeric (with - or _)")
    private String code;

    @Size(max = 500)
    private String description;

    @NotNull(message = "Discount type is required")
    private DiscountType discountType;

    @NotNull(message = "Discount value is required")
    @DecimalMin(value = "0.01", message = "Discount value must be positive")
    private BigDecimal discountValue;

    private String currency;

    @Min(value = 1, message = "Max uses must be at least 1")
    private Integer maxUses;

    @Min(value = 1, message = "Max uses per user must be at least 1")
    private Integer maxUsesPerUser;

    @DecimalMin(value = "0", message = "Min purchase amount cannot be negative")
    private BigDecimal minPurchaseAmount;

    @DecimalMin(value = "0.01", message = "Max discount amount must be positive")
    private BigDecimal maxDiscountAmount;

    private UUID eventId;

    private Instant validFrom;

    private Instant validUntil;
}
