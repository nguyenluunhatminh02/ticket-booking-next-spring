package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.QueueStatus;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class QueuePositionResponse {
    private UUID id;
    private UUID eventId;
    private String eventName;
    private String queueToken;
    private Integer position;
    private Integer totalInQueue;
    private QueueStatus status;
    private Integer estimatedWaitMinutes;
    private Instant activatedAt;
    private Instant expiresAt;
    private Instant joinedAt;
}
