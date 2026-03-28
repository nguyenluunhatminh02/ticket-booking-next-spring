package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.CreateEventRequest;
import com.minh.ticket_booking.booking.dto.request.CreateTicketTierRequest;
import com.minh.ticket_booking.booking.dto.response.EventResponse;
import com.minh.ticket_booking.booking.dto.response.SeatMapResponse;
import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.service.EventService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/events")
@RequiredArgsConstructor
public class EventController {

    private final EventService eventService;

    // === PUBLIC ENDPOINTS ===

    @GetMapping
    public ResponseEntity<Page<EventResponse>> listEvents(
            @RequestParam(required = false) List<EventStatus> status,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) Instant fromDate,
            @RequestParam(required = false) Instant toDate,
            @PageableDefault(size = 20, sort = "eventDate", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(eventService.listEvents(status, category, city, fromDate, toDate, pageable));
    }

    @GetMapping("/{eventId}")
    public ResponseEntity<EventResponse> getEvent(@PathVariable UUID eventId) {
        return ResponseEntity.ok(eventService.getEvent(eventId));
    }

    @GetMapping("/search")
    public ResponseEntity<Page<EventResponse>> searchEvents(
            @RequestParam String q,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(eventService.searchEvents(q, pageable));
    }

    @GetMapping("/{eventId}/seats")
    public ResponseEntity<SeatMapResponse> getSeatMap(@PathVariable UUID eventId) {
        return ResponseEntity.ok(eventService.getSeatMap(eventId));
    }

    // === ADMIN ENDPOINTS ===

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EventResponse> createEvent(
            @Valid @RequestBody CreateEventRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(eventService.createEvent(request, user));
    }

    @PostMapping("/{eventId}/tiers")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EventResponse> addTicketTier(
            @PathVariable UUID eventId,
            @Valid @RequestBody CreateTicketTierRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(eventService.addTicketTier(eventId, request));
    }

    @PostMapping("/{eventId}/publish")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EventResponse> publishEvent(@PathVariable UUID eventId) {
        return ResponseEntity.ok(eventService.publishEvent(eventId));
    }

    @PostMapping("/{eventId}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EventResponse> cancelEvent(@PathVariable UUID eventId) {
        return ResponseEntity.ok(eventService.cancelEvent(eventId));
    }

    @PutMapping("/{eventId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EventResponse> updateEvent(
            @PathVariable UUID eventId,
            @Valid @RequestBody CreateEventRequest request) {
        return ResponseEntity.ok(eventService.updateEvent(eventId, request));
    }
}
