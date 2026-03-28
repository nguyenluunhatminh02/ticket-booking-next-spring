package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.config.MuxProperties;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.Venue;
import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventMode;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import com.minh.ticket_booking.booking.service.MuxTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("LivestreamController Tests")
class LivestreamControllerTest {

    @Mock private MuxTokenService muxTokenService;
    @Mock private MuxProperties muxProperties;
    @Mock private TicketRepository ticketRepository;
    @Mock private EventRepository eventRepository;

    @InjectMocks
    private LivestreamController livestreamController;

    private UUID eventId;
    private UUID userId;
    private UserPrincipal principal;
    private Event onlineEvent;

    @BeforeEach
    void setUp() {
        eventId = UUID.randomUUID();
        userId = UUID.randomUUID();

        principal = new UserPrincipal(
                userId,
                "test@example.com",
                "password",
                "Test",
                "User",
                true,
                true,
                true,
                false,
                Collections.emptyList()
        );

        Venue venue = new Venue();
        venue.setId(UUID.randomUUID());
        venue.setName("Test Venue");
        venue.setCity("Ho Chi Minh");

        onlineEvent = Event.builder()
                .id(eventId)
                .name("Online Concert")
                .category(EventCategory.CONCERT)
                .status(EventStatus.ON_SALE)
                .eventMode(EventMode.ONLINE)
                .muxPlaybackId("S84CVC01D52WJWkYhwiHsdOE8QQF1ubf7YJ014JcHJoAo")
                .venue(venue)
                .eventDate(Instant.now().minusSeconds(3600)) // Event started 1 hour ago
                .totalTickets(500)
                .availableTickets(200)
                .maxTicketsPerUser(4)
                .queueEnabled(false)
                .build();
    }

    @Test
    @DisplayName("Should return playback token for user with valid ticket")
    void getPlaybackToken_ShouldReturnToken_WhenUserHasValidTicket() {
        when(muxTokenService.isConfigured()).thenReturn(true);
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(onlineEvent));
        when(ticketRepository.existsByUserIdAndEventIdAndStatus(userId, eventId, TicketStatus.VALID))
                .thenReturn(true);
        when(muxTokenService.generatePlaybackToken(anyString())).thenReturn("mock-playback-token");
        when(muxTokenService.generateThumbnailToken(anyString())).thenReturn("mock-thumbnail-token");
        when(muxTokenService.generateStoryboardToken(anyString())).thenReturn("mock-storyboard-token");
        when(muxProperties.getPlaybackTokenExpirySeconds()).thenReturn(7200);

        ResponseEntity<?> response = livestreamController.getPlaybackToken(eventId, principal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
    }

    @Test
    @DisplayName("Should return 403 when user has no valid ticket")
    void getPlaybackToken_ShouldReturn403_WhenNoValidTicket() {
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(onlineEvent));
        when(ticketRepository.existsByUserIdAndEventIdAndStatus(userId, eventId, TicketStatus.VALID))
                .thenReturn(false);

        ResponseEntity<?> response = livestreamController.getPlaybackToken(eventId, principal);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    @DisplayName("Should return 400 for OFFLINE event")
    void getPlaybackToken_ShouldReturn400_WhenEventIsOffline() {
        onlineEvent.setEventMode(EventMode.OFFLINE);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(onlineEvent));

        ResponseEntity<?> response = livestreamController.getPlaybackToken(eventId, principal);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    @DisplayName("Should return 400 when no playback ID configured")
    void getPlaybackToken_ShouldReturn400_WhenNoPlaybackId() {
        onlineEvent.setMuxPlaybackId(null);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(onlineEvent));

        ResponseEntity<?> response = livestreamController.getPlaybackToken(eventId, principal);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    @DisplayName("Should use public playback when Mux signing is not configured")
    void getPlaybackToken_ShouldReturn200_WhenMuxSigningNotConfigured() {
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(onlineEvent));
        when(ticketRepository.existsByUserIdAndEventIdAndStatus(userId, eventId, TicketStatus.VALID))
                .thenReturn(true);
        when(muxTokenService.isConfigured()).thenReturn(false);
        when(muxProperties.getPlaybackTokenExpirySeconds()).thenReturn(7200);

        ResponseEntity<?> response = livestreamController.getPlaybackToken(eventId, principal);

        // Controller falls through to public playback mode (no signed tokens), still returns 200
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    @DisplayName("Should return HYBRID event access correctly")
    void getPlaybackToken_ShouldWork_ForHybridEvent() {
        onlineEvent.setEventMode(EventMode.HYBRID);

        when(muxTokenService.isConfigured()).thenReturn(true);
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(onlineEvent));
        when(ticketRepository.existsByUserIdAndEventIdAndStatus(userId, eventId, TicketStatus.VALID))
                .thenReturn(true);
        when(muxTokenService.generatePlaybackToken(anyString())).thenReturn("token");
        when(muxTokenService.generateThumbnailToken(anyString())).thenReturn("thumb");
        when(muxTokenService.generateStoryboardToken(anyString())).thenReturn("story");
        when(muxProperties.getPlaybackTokenExpirySeconds()).thenReturn(7200);

        ResponseEntity<?> response = livestreamController.getPlaybackToken(eventId, principal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    @DisplayName("checkAccess should return correct access info")
    void checkAccess_ShouldReturnAccessInfo() {
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(onlineEvent));
        when(ticketRepository.existsByUserIdAndEventIdAndStatus(userId, eventId, TicketStatus.VALID))
                .thenReturn(true);

        ResponseEntity<?> response = livestreamController.checkAccess(eventId, principal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertNotNull(body);
        assertTrue((Boolean) body.get("canWatch"));
        assertTrue((Boolean) body.get("isStreamingEvent"));
        assertTrue((Boolean) body.get("hasPlayback"));
        assertTrue((Boolean) body.get("hasValidTicket"));
    }

    @Test
    @DisplayName("checkAccess should return canWatch=false when no ticket")
    void checkAccess_ShouldReturnCanWatchFalse_WhenNoTicket() {
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(onlineEvent));
        when(ticketRepository.existsByUserIdAndEventIdAndStatus(userId, eventId, TicketStatus.VALID))
                .thenReturn(false);

        ResponseEntity<?> response = livestreamController.checkAccess(eventId, principal);

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertFalse((Boolean) body.get("canWatch"));
    }
}
