package com.minh.ticket_booking.booking.entity;

import com.minh.ticket_booking.booking.entity.enums.SagaStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Persists the state of a Booking Saga (Orchestration pattern).
 * Each saga tracks a distributed transaction across:
 *   Step 1: Reserve seats
 *   Step 2: Process payment
 *   Step 3: Issue tickets
 *
 * If any step fails, compensation steps are executed in reverse order.
 */
@Entity
@Table(name = "booking_sagas")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingSaga {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private UUID eventId;

    private UUID reservationId;
    private UUID paymentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private SagaStatus status;

    @Column(name = "current_step", length = 50)
    private String currentStep;

    @Column(columnDefinition = "TEXT")
    private String failureReason;

    @Column(name = "compensation_details", columnDefinition = "TEXT")
    private String compensationDetails;

    @OneToMany(mappedBy = "saga", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("stepOrder ASC")
    @Builder.Default
    private List<SagaStep> steps = new ArrayList<>();

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    private Instant completedAt;

    public void addStep(SagaStep step) {
        steps.add(step);
        step.setSaga(this);
    }
}
