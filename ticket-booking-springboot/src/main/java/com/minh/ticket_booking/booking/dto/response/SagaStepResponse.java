package com.minh.ticket_booking.booking.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Response DTO for an individual saga step.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SagaStepResponse {

    private String stepName;
    private int stepOrder;
    private String status;
    private String response;
    private String failureReason;
    private boolean compensated;
    private String compensationDetails;
    private Instant createdAt;
    private Instant completedAt;
}
