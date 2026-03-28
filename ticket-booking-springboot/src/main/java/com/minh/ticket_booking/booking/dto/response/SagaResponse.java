package com.minh.ticket_booking.booking.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Response DTO for a booking saga, showing status of each step.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SagaResponse {

    private UUID sagaId;
    private UUID userId;
    private UUID eventId;
    private UUID reservationId;
    private UUID paymentId;
    private String status;
    private String currentStep;
    private String failureReason;
    private String compensationDetails;
    private List<SagaStepResponse> steps;
    private Instant createdAt;
    private Instant completedAt;
}
