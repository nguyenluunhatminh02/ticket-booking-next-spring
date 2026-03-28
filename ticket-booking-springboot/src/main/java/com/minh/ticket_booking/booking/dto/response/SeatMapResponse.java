package com.minh.ticket_booking.booking.dto.response;

import lombok.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SeatMapResponse {
    private UUID eventId;
    private String eventName;
    private Map<String, List<SeatResponse>> sections;
    private Integer totalSeats;
    private Integer availableSeats;
}
