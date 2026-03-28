package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.SagaBookingRequest;
import com.minh.ticket_booking.booking.dto.response.SagaResponse;
import com.minh.ticket_booking.booking.service.saga.BookingSagaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * REST controller for the Booking Saga (Orchestration-based Saga Pattern).
 *
 * Endpoints:
 *   POST   /api/v1/saga/book       — Start a full booking saga (reserve → pay → issue tickets)
 *   GET    /api/v1/saga/{sagaId}   — Get saga status with step details
 *   POST   /api/v1/saga/{sagaId}/compensate — Force compensation (rollback)
 *   GET    /api/v1/saga/my-sagas   — Get all sagas for current user
 */
@RestController
@RequestMapping("/api/v1/saga")
@RequiredArgsConstructor
public class SagaController {

    private final BookingSagaService sagaService;

    @PostMapping("/book")
    public ResponseEntity<SagaResponse> startBookingSaga(
            @Valid @RequestBody SagaBookingRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        SagaResponse response = sagaService.startBookingSaga(request, principal.getId());
        HttpStatus status = "COMPLETED".equals(response.getStatus())
                ? HttpStatus.CREATED
                : HttpStatus.CONFLICT;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/{sagaId}")
    public ResponseEntity<SagaResponse> getSaga(@PathVariable UUID sagaId) {
        return ResponseEntity.ok(sagaService.getSaga(sagaId));
    }

    @PostMapping("/{sagaId}/compensate")
    public ResponseEntity<SagaResponse> compensateSaga(@PathVariable UUID sagaId) {
        return ResponseEntity.ok(sagaService.compensateSaga(sagaId));
    }

    @GetMapping("/my-sagas")
    public ResponseEntity<List<SagaResponse>> getMySagas(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(sagaService.getUserSagas(principal.getId()));
    }
}
