package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.ReserveTicketsRequest;
import com.minh.ticket_booking.booking.dto.response.ReservationResponse;
import com.minh.ticket_booking.booking.service.ReservationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final ReservationService reservationService;

    @PostMapping("/reserve")
    public ResponseEntity<ReservationResponse> reserveTickets(
            @Valid @RequestBody ReserveTicketsRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reservationService.reserveTickets(request, user));
    }

    @GetMapping
    public ResponseEntity<List<ReservationResponse>> getMyReservations(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(reservationService.getUserReservations(principal.getId()));
    }

    @GetMapping("/{reservationId}")
    public ResponseEntity<ReservationResponse> getReservation(
            @PathVariable UUID reservationId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(reservationService.getReservation(reservationId, principal.getId()));
    }

    @PostMapping("/{reservationId}/cancel")
    public ResponseEntity<ReservationResponse> cancelReservation(
            @PathVariable UUID reservationId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(reservationService.cancelReservation(reservationId, principal.getId()));
    }
}
