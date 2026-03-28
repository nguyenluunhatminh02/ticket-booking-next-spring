package com.minh.ticket_booking.booking.entity;

import com.minh.ticket_booking.booking.entity.enums.PricingPhase;
import com.minh.ticket_booking.booking.entity.enums.TierType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ticket_tiers")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TicketTier {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private Integer totalQuantity;

    @Column(nullable = false)
    private Integer availableQuantity;

    @Column(nullable = false)
    private Integer maxPerUser;

    @Column(nullable = false)
    private Integer sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private PricingPhase pricingPhase = PricingPhase.REGULAR;

    @Column(precision = 10, scale = 2)
    private BigDecimal earlyBirdPrice;

    @Column(precision = 10, scale = 2)
    private BigDecimal lastMinutePrice;

    private Instant earlyBirdEndDate;
    private Instant lastMinuteStartDate;

    private Integer groupMinQuantity;

    @Column(precision = 5, scale = 2)
    private BigDecimal groupDiscountPercent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private TierType tierType = TierType.ASSIGNED;

    private String zoneName;
    private Integer zoneCapacity;

    @Version
    private Long version;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    /**
     * Returns the effective price based on current date and pricing phase.
     */
    public BigDecimal getEffectivePrice() {
        Instant now = Instant.now();
        if (earlyBirdPrice != null && earlyBirdEndDate != null && now.isBefore(earlyBirdEndDate)) {
            return earlyBirdPrice;
        }
        if (lastMinutePrice != null && lastMinuteStartDate != null && now.isAfter(lastMinuteStartDate)) {
            return lastMinutePrice;
        }
        return price;
    }
}
