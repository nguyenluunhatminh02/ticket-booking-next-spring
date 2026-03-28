package com.minh.ticket_booking.booking.dto.response;

import lombok.*;

import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class OrganizerResponse {
    private UUID id;
    private UUID userId;
    private String name;
    private String description;
    private String logoUrl;
    private String website;
    private String contactEmail;
    private String contactPhone;
    private Long followerCount;
    private boolean verified;
    private boolean following; // for current user context
}
