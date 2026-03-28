package com.minh.ticket_booking.booking.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * Request DTO for starting a booking saga.
 * Combines reservation + payment in a single request for the saga orchestrator.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SagaBookingRequest {

    @NotNull(message = "Event ID is required")
    private UUID eventId;

    @NotNull(message = "Tier ID is required")
    private UUID tierId;

    private List<UUID> seatIds;

    @Min(value = 1, message = "Quantity must be at least 1")
    private int quantity;

    @NotNull(message = "Payment provider is required")
    private String paymentProvider;
}
