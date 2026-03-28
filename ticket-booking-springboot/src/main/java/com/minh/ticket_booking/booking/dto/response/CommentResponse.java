package com.minh.ticket_booking.booking.dto.response;

import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CommentResponse {
    private UUID id;
    private UUID userId;
    private String userName;
    private String userAvatarUrl;
    private String content;
    private Integer rating;
    private String badgeType;
    private String badgeLabel;
    private boolean edited;
    private List<CommentResponse> replies;
    private Instant createdAt;
    private Instant updatedAt;
}
