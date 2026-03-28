package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.config.MuxProperties;
import com.minh.ticket_booking.booking.dto.response.LivestreamTokenResponse;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.enums.EventMode;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import com.minh.ticket_booking.booking.service.MuxTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Controller for livestream/video playback access.
 * 
 * Flow:
 * 1. User buys a ticket for an ONLINE/HYBRID event (via existing reservation + payment flow)
 * 2. User goes to "My Tickets" and clicks "Watch Now"
 * 3. Frontend calls GET /api/v1/livestream/{eventId}/token
 * 4. Backend verifies the user has a VALID ticket for this event
 * 5. Backend generates a signed Mux playback token
 * 6. Frontend receives the token and plays the video via <MuxPlayer />
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/livestream")
@RequiredArgsConstructor
public class LivestreamController {

    private final MuxTokenService muxTokenService;
    private final MuxProperties muxProperties;
    private final TicketRepository ticketRepository;
    private final EventRepository eventRepository;

    /**
     * Verify ticket ownership and return signed Mux playback tokens.
     * 
     * Only users with a VALID ticket for the given event can get playback tokens.
     * The event must be ONLINE or HYBRID mode and have a muxPlaybackId configured.
     */
    @GetMapping("/{eventId}/token")
    public ResponseEntity<?> getPlaybackToken(
            @PathVariable UUID eventId,
            @AuthenticationPrincipal UserPrincipal principal) {

        // 1. Find the event
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId.toString()));

        // 2. Verify event supports streaming
        if (event.getEventMode() != EventMode.ONLINE && event.getEventMode() != EventMode.HYBRID) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "This event does not have a livestream"));
        }

        // 2b. Verify event date has arrived (cannot watch before event starts)
        if (event.getEventDate() != null && Instant.now().isBefore(event.getEventDate())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of(
                            "error", "Livestream is not available yet. The event starts on " + event.getEventDate(),
                            "eventNotStarted", true,
                            "eventDate", event.getEventDate().toString()
                    ));
        }

        // 3. Verify event has a Mux playback ID
        String playbackId = event.getMuxPlaybackId();
        if (playbackId == null || playbackId.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Livestream is not yet available for this event"));
        }

        // 4. Verify user has a VALID ticket for this event
        UUID userId = principal.getId();
        boolean hasValidTicket = ticketRepository.existsByUserIdAndEventIdAndStatus(
                userId, eventId, TicketStatus.VALID);

        if (!hasValidTicket) {
            log.warn("User {} attempted to access livestream for event {} without a valid ticket",
                    userId, eventId);
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of(
                            "error", "You need a valid ticket to watch this livestream",
                            "requiresTicket", true
                    ));
        }

        // 5. Generate tokens (signed if configured, otherwise public playback)
        String playbackToken = null;
        String thumbnailToken = null;
        String storyboardToken = null;

        if (muxTokenService.isConfigured()) {
            try {
                playbackToken = muxTokenService.generatePlaybackToken(playbackId);
                thumbnailToken = muxTokenService.generateThumbnailToken(playbackId);
                storyboardToken = muxTokenService.generateStoryboardToken(playbackId);
                log.info("Issued signed Mux playback token for user {} on event {}", userId, eventId);
            } catch (Exception e) {
                log.warn("Failed to generate signed tokens, falling back to public playback: {}", e.getMessage());
            }
        } else {
            log.info("Mux signing not configured, using public playback for user {} on event {}", userId, eventId);
        }

        LivestreamTokenResponse response = LivestreamTokenResponse.builder()
                .playbackId(playbackId)
                .playbackToken(playbackToken)
                .thumbnailToken(thumbnailToken)
                .storyboardToken(storyboardToken)
                .eventName(event.getName())
                .expiresInSeconds(muxProperties.getPlaybackTokenExpirySeconds())
                .build();

        return ResponseEntity.ok(response);
    }

    /**
     * Check if a user has access to a livestream without generating tokens.
     * Used by the frontend to show/hide the "Watch Now" button.
     */
    @GetMapping("/{eventId}/access")
    public ResponseEntity<?> checkAccess(
            @PathVariable UUID eventId,
            @AuthenticationPrincipal UserPrincipal principal) {

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId.toString()));

        boolean isStreamingEvent = (event.getEventMode() == EventMode.ONLINE
                || event.getEventMode() == EventMode.HYBRID);
        boolean hasPlayback = event.getMuxPlaybackId() != null && !event.getMuxPlaybackId().isEmpty();
        boolean hasValidTicket = ticketRepository.existsByUserIdAndEventIdAndStatus(
                principal.getId(), eventId, TicketStatus.VALID);
        boolean eventStarted = event.getEventDate() == null || !Instant.now().isBefore(event.getEventDate());

        return ResponseEntity.ok(Map.of(
                "eventId", eventId,
                "isStreamingEvent", isStreamingEvent,
                "hasPlayback", hasPlayback,
                "hasValidTicket", hasValidTicket,
                "eventStarted", eventStarted,
                "eventDate", event.getEventDate() != null ? event.getEventDate().toString() : "",
                "canWatch", isStreamingEvent && hasPlayback && hasValidTicket && eventStarted
        ));
    }
}
