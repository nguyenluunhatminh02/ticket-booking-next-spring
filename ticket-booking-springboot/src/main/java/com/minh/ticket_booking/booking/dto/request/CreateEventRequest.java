package com.minh.ticket_booking.booking.dto.request;

import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CreateEventRequest {
    @NotNull private UUID venueId;
    @NotBlank private String name;
    private String description;
    private String artistName;
    @NotNull private EventCategory category;
    @NotNull @Future private Instant eventDate;
    private Instant doorsOpenAt;
    private String coverImageUrl;
    @Positive private Integer maxTicketsPerUser;
    private Boolean queueEnabled;
}
