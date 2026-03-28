package com.minh.ticket_booking.booking.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LivestreamTokenResponse {

    /**
     * The Mux playback ID.
     */
    private String playbackId;

    /**
     * Signed JWT token for video playback.
     */
    private String playbackToken;

    /**
     * Signed JWT token for thumbnail access.
     */
    private String thumbnailToken;

    /**
     * Signed JWT token for storyboard access.
     */
    private String storyboardToken;

    /**
     * Event name for display.
     */
    private String eventName;

    /**
     * Token expiry in seconds from now.
     */
    private int expiresInSeconds;
}
