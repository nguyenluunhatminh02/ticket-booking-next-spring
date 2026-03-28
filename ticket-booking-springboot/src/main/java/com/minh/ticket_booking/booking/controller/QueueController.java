package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.response.QueuePositionResponse;
import com.minh.ticket_booking.booking.service.QueueService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/queue")
@RequiredArgsConstructor
public class QueueController {

    private final QueueService queueService;

    @PostMapping("/join/{eventId}")
    public ResponseEntity<QueuePositionResponse> joinQueue(
            @PathVariable UUID eventId,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(queueService.joinQueue(eventId, user));
    }

    @GetMapping("/position/{queueToken}")
    public ResponseEntity<QueuePositionResponse> getQueuePosition(
            @PathVariable String queueToken) {
        return ResponseEntity.ok(queueService.getQueuePosition(queueToken));
    }

    @PostMapping("/leave/{queueToken}")
    public ResponseEntity<Void> leaveQueue(
            @PathVariable String queueToken,
            @AuthenticationPrincipal UserPrincipal principal) {
        queueService.leaveQueue(queueToken, principal.getId());
        return ResponseEntity.ok().build();
    }
}
