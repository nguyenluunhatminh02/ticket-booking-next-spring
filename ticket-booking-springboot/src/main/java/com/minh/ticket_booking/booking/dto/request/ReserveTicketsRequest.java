package com.minh.ticket_booking.booking.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.List;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReserveTicketsRequest {
    @NotNull private UUID eventId;
    @NotNull private UUID tierId;
    private List<UUID> seatIds;
    @Builder.Default
    @Min(1) private int quantity = 1;
}
