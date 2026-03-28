package com.minh.ticket_booking.booking.dto.response;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EventScheduleResponse {
    private UUID id;
    private String title;
    private String description;
    private String performer;
    private Integer dayNumber;
    private Instant startTime;
    private Instant endTime;
    private Integer sortOrder;
}
