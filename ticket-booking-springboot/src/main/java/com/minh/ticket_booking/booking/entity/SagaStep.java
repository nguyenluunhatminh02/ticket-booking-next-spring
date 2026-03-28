package com.minh.ticket_booking.booking.entity;

import com.minh.ticket_booking.booking.entity.enums.SagaStepStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Represents a single step within a Booking Saga.
 * Tracks execution and compensation status for each step.
 */
@Entity
@Table(name = "saga_steps")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SagaStep {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "saga_id", nullable = false)
    private BookingSaga saga;

    @Column(name = "step_name", nullable = false, length = 50)
    private String stepName;

    @Column(name = "step_order", nullable = false)
    private int stepOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SagaStepStatus status;

    @Column(columnDefinition = "TEXT")
    private String request;

    @Column(columnDefinition = "TEXT")
    private String response;

    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;

    @Column(name = "compensated")
    @Builder.Default
    private boolean compensated = false;

    @Column(name = "compensation_details", columnDefinition = "TEXT")
    private String compensationDetails;

    @CreationTimestamp
    private Instant createdAt;

    private Instant completedAt;
}
