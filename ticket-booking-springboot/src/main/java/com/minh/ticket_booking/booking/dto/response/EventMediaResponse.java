package com.minh.ticket_booking.booking.dto.response;

import com.minh.ticket_booking.booking.entity.enums.MediaType;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EventMediaResponse {
    private UUID id;
    private UUID eventId;
    private MediaType mediaType;
    private String filePath;
    private String fileName;
    private Long fileSize;
    private String contentType;
    private String caption;
    private Integer sortOrder;
    private String url;
    private Instant createdAt;
}
