package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.CheckInRequest;
import com.minh.ticket_booking.booking.dto.response.CheckInResponse;
import com.minh.ticket_booking.booking.service.CheckInService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/check-in")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class CheckInController {

    private final CheckInService checkInService;

    @PostMapping
    public ResponseEntity<CheckInResponse> checkIn(
            @Valid @RequestBody CheckInRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.ok(checkInService.checkIn(request, user));
    }

    @GetMapping("/event/{eventId}")
    public ResponseEntity<Page<CheckInResponse>> getCheckInsByEvent(
            @PathVariable UUID eventId,
            @PageableDefault(size = 50, sort = "checkedInAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(checkInService.getCheckInsByEvent(eventId, pageable));
    }

    @GetMapping("/event/{eventId}/count")
    public ResponseEntity<Map<String, Long>> getCheckInCount(@PathVariable UUID eventId) {
        long count = checkInService.getCheckInCount(eventId);
        return ResponseEntity.ok(Map.of("checkInCount", count));
    }
}
