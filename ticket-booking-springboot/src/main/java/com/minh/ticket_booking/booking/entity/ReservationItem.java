package com.minh.ticket_booking.booking.entity;

import com.minh.ticket_booking.booking.entity.enums.ReservationItemStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reservation_items")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReservationItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reservation_id", nullable = false)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seat_id")
    private Seat seat;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tier_id", nullable = false)
    private TicketTier tier;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal priceAtBooking;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationItemStatus status;

    @CreationTimestamp
    private Instant createdAt;
}
