package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.DiscountType;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CouponResponse {
    private UUID id;
    private String code;
    private String description;
    private DiscountType discountType;
    private BigDecimal discountValue;
    private String currency;
    private Integer maxUses;
    private Integer currentUses;
    private Integer maxUsesPerUser;
    private BigDecimal minPurchaseAmount;
    private BigDecimal maxDiscountAmount;
    private UUID eventId;
    private String eventName;
    private Instant validFrom;
    private Instant validUntil;
    private Boolean active;
    private Instant createdAt;
}
