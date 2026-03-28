package com.minh.ticket_booking.booking.dto.response;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CheckInResponse {
    private UUID id;
    private String ticketCode;
    private String eventName;
    private String tierName;
    private String seatLabel;
    private String attendeeName;
    private String attendeeEmail;
    private boolean successful;
    private String failureReason;
    private Instant checkedInAt;
}
