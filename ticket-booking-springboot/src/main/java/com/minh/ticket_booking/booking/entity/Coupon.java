package com.minh.ticket_booking.booking.entity;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.booking.entity.enums.DiscountType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "coupons")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Coupon {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "discount_type", nullable = false, length = 20)
    private DiscountType discountType;

    @Column(name = "discount_value", nullable = false, precision = 10, scale = 2)
    private BigDecimal discountValue;

    @Column(length = 3)
    @Builder.Default
    private String currency = "USD";

    private Integer maxUses;

    @Column(nullable = false)
    @Builder.Default
    private Integer currentUses = 0;

    @Builder.Default
    private Integer maxUsesPerUser = 1;

    @Column(precision = 10, scale = 2)
    private BigDecimal minPurchaseAmount;

    @Column(precision = 10, scale = 2)
    private BigDecimal maxDiscountAmount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private Event event;

    @Column(nullable = false)
    private Instant validFrom;

    private Instant validUntil;

    @Column(nullable = false)
    @Builder.Default
    private Boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    /**
     * Check if this coupon is currently valid (active, within date range, uses not exhausted).
     */
    public boolean isValid() {
        if (!active) return false;
        Instant now = Instant.now();
        if (validFrom != null && now.isBefore(validFrom)) return false;
        if (validUntil != null && now.isAfter(validUntil)) return false;
        if (maxUses != null && currentUses >= maxUses) return false;
        return true;
    }

    /**
     * Calculate the discount amount for a given cart total.
     */
    public BigDecimal calculateDiscount(BigDecimal cartTotal) {
        BigDecimal discount;
        if (discountType == DiscountType.PERCENTAGE) {
            discount = cartTotal.multiply(discountValue).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            if (maxDiscountAmount != null && discount.compareTo(maxDiscountAmount) > 0) {
                discount = maxDiscountAmount;
            }
        } else {
            // FIXED_AMOUNT
            discount = discountValue;
        }
        // Discount cannot exceed cart total
        if (discount.compareTo(cartTotal) > 0) {
            discount = cartTotal;
        }
        return discount;
    }

    public void incrementUsage() {
        this.currentUses = (this.currentUses == null ? 0 : this.currentUses) + 1;
    }

    public void decrementUsage() {
        if (this.currentUses != null && this.currentUses > 0) {
            this.currentUses--;
        }
    }
}
