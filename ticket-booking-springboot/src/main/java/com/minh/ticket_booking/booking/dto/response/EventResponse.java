package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventMode;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EventResponse {
    private UUID id;
    private String name;
    private String description;
    private String artistName;
    private EventCategory category;
    private EventStatus status;
    private EventMode eventMode;
    private String streamingUrl;
    private String muxPlaybackId;
    private String bannerUrl;
    private Instant eventDate;
    private Instant endDate;
    private Instant doorsOpenAt;
    private String coverImageUrl;
    private Integer totalTickets;
    private Integer availableTickets;
    private Instant onSaleAt;
    private Instant presaleAt;
    private Integer maxTicketsPerUser;
    private Boolean queueEnabled;
    private VenueResponse venue;
    private OrganizerResponse organizer;
    private List<TicketTierResponse> ticketTiers;
    private List<EventScheduleResponse> schedules;
    private Instant createdAt;
    private Instant updatedAt;
}
