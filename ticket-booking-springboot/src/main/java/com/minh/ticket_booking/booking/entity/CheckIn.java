package com.minh.ticket_booking.booking.entity;

import com.minh.ticket_booking.auth.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "check_ins")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CheckIn {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "checked_in_by", nullable = false)
    private User checkedInBy;

    private Double checkInLatitude;
    private Double checkInLongitude;
    private String deviceInfo;

    @Column(nullable = false)
    @Builder.Default
    private Boolean successful = true;

    private String failureReason;

    @Builder.Default
    private Instant checkedInAt = Instant.now();
}
