package com.minh.ticket_booking.booking.entity;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.booking.entity.enums.ResaleStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Represents a ticket listed for resale on the marketplace.
 * Implements a state machine: LISTED → LOCKED → SOLD / CANCELLED / EXPIRED
 */
@Entity
@Table(name = "resale_listings", indexes = {
    @Index(name = "idx_resale_event_status", columnList = "event_id, status"),
    @Index(name = "idx_resale_seller", columnList = "seller_id"),
    @Index(name = "idx_resale_buyer", columnList = "buyer_id")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ResaleListing {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket originalTicket;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seller_id", nullable = false)
    private User seller;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "buyer_id")
    private User buyer;

    /** The new ticket issued to the buyer after successful resale */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "new_ticket_id")
    private Ticket newTicket;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal askingPrice;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal originalPrice;

    @Column(nullable = false, length = 3)
    @Builder.Default
    private String currency = "USD";

    /** Platform fee percentage (e.g., 5.00 = 5%) */
    @Column(precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal platformFeePercent = new BigDecimal("5.00");

    /** Calculated platform fee amount */
    @Column(precision = 10, scale = 2)
    private BigDecimal platformFeeAmount;

    /** Amount seller receives (askingPrice - platformFee) */
    @Column(precision = 10, scale = 2)
    private BigDecimal sellerPayout;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private ResaleStatus status = ResaleStatus.LISTED;

    /** When a buyer locks the listing, it expires after this time */
    private Instant lockExpiresAt;

    private Instant soldAt;
    private Instant cancelledAt;

    @Version
    private Long version;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    // === State machine transitions ===

    public void lock(User buyer) {
        if (this.status != ResaleStatus.LISTED) {
            throw new IllegalStateException("Cannot lock listing in status: " + this.status);
        }
        this.status = ResaleStatus.LOCKED;
        this.buyer = buyer;
        this.lockExpiresAt = Instant.now().plusSeconds(600); // 10 minute lock
    }

    public void completeSale(Ticket newTicket) {
        if (this.status != ResaleStatus.LOCKED) {
            throw new IllegalStateException("Cannot complete sale in status: " + this.status);
        }
        this.status = ResaleStatus.SOLD;
        this.newTicket = newTicket;
        this.soldAt = Instant.now();

        // Calculate fees
        this.platformFeeAmount = this.askingPrice
                .multiply(this.platformFeePercent)
                .divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
        this.sellerPayout = this.askingPrice.subtract(this.platformFeeAmount);
    }

    public void cancel() {
        if (this.status != ResaleStatus.LISTED && this.status != ResaleStatus.LOCKED) {
            throw new IllegalStateException("Cannot cancel listing in status: " + this.status);
        }
        this.status = ResaleStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.buyer = null;
        this.lockExpiresAt = null;
    }

    public void releaseLock() {
        if (this.status != ResaleStatus.LOCKED) {
            throw new IllegalStateException("Cannot release lock in status: " + this.status);
        }
        this.status = ResaleStatus.LISTED;
        this.buyer = null;
        this.lockExpiresAt = null;
    }

    public void expire() {
        if (this.status == ResaleStatus.SOLD) {
            throw new IllegalStateException("Cannot expire a sold listing");
        }
        this.status = ResaleStatus.EXPIRED;
    }

    public boolean isLockExpired() {
        return this.status == ResaleStatus.LOCKED
                && this.lockExpiresAt != null
                && Instant.now().isAfter(this.lockExpiresAt);
    }
}
