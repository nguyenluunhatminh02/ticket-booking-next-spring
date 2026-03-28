package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.PricingPhase;
import com.minh.ticket_booking.booking.entity.enums.TierType;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TicketTierResponse {
    private UUID id;
    private String name;
    private String description;
    private BigDecimal price;
    private BigDecimal effectivePrice;
    private String currency;
    private Integer totalQuantity;
    private Integer availableQuantity;
    private Integer maxPerUser;
    private Integer sortOrder;
    private PricingPhase pricingPhase;
    private BigDecimal earlyBirdPrice;
    private BigDecimal lastMinutePrice;
    private Instant earlyBirdEndDate;
    private Instant lastMinuteStartDate;
    private TierType tierType;
    private String zoneName;
    private Integer zoneCapacity;
    private Integer groupMinQuantity;
    private BigDecimal groupDiscountPercent;
}
