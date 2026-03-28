package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.booking.service.SeatLockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * WebSocket controller for real-time seat map interactions.
 *
 * When User A selects a seat, it immediately broadcasts to all connected clients
 * so User B sees the seat as "LOCKED" in real-time without page refresh.
 *
 * Protocol:
 * - Client subscribes to /topic/events/{eventId}/seats for updates
 * - Client sends to /app/seats/{eventId}/lock to lock a seat
 * - Client sends to /app/seats/{eventId}/unlock to release a seat
 * - Server broadcasts seat status changes to all subscribers
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class SeatWebSocketController {

    private final SeatLockService seatLockService;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Lock a seat temporarily (5 min TTL).
     * Broadcast to all clients viewing the same event seat map.
     */
    @MessageMapping("/seats/{eventId}/lock")
    public void lockSeat(@DestinationVariable String eventId,
                         @Payload Map<String, String> payload,
                         Principal principal) {
        String seatId = payload.get("seatId");
        String userId = principal != null ? principal.getName() : payload.get("userId");

        if (seatId == null || userId == null) {
            log.warn("Invalid seat lock request: seatId={}, userId={}", seatId, userId);
            return;
        }

        boolean locked = seatLockService.lockSeat(
                UUID.fromString(eventId), UUID.fromString(seatId), userId);

        if (locked) {
            // Broadcast seat status change to all clients
            Map<String, Object> lockMsg = new HashMap<>();
            lockMsg.put("type", "SEAT_LOCKED");
            lockMsg.put("seatId", seatId);
            lockMsg.put("lockedBy", userId);
            lockMsg.put("ttl", 300);
            messagingTemplate.convertAndSend(
                    "/topic/events/" + eventId + "/seat-updates",
                    (Object) lockMsg
            );
            log.debug("Seat {} locked by user {} for event {}", seatId, userId, eventId);
        } else {
            // Notify the user that the seat is already locked
            if (principal != null) {
                messagingTemplate.convertAndSendToUser(
                        principal.getName(),
                        "/queue/seat-errors",
                        Map.of(
                                "type", "SEAT_ALREADY_LOCKED",
                                "seatId", seatId,
                                "message", "This seat is currently being selected by another user"
                        )
                );
            }
        }
    }

    /**
     * Unlock a seat (user changed mind before checkout).
     */
    @MessageMapping("/seats/{eventId}/unlock")
    public void unlockSeat(@DestinationVariable String eventId,
                           @Payload Map<String, String> payload,
                           Principal principal) {
        String seatId = payload.get("seatId");
        String userId = principal != null ? principal.getName() : payload.get("userId");

        if (seatId == null || userId == null) return;

        boolean unlocked = seatLockService.unlockSeat(
                UUID.fromString(eventId), UUID.fromString(seatId), userId);

        if (unlocked) {
            Map<String, Object> unlockMsg = new HashMap<>();
            unlockMsg.put("type", "SEAT_UNLOCKED");
            unlockMsg.put("seatId", seatId);
            messagingTemplate.convertAndSend(
                    "/topic/events/" + eventId + "/seat-updates",
                    (Object) unlockMsg
            );
            log.debug("Seat {} unlocked by user {} for event {}", seatId, userId, eventId);
        }
    }

    /**
     * Get current locks for an event (when a new user joins the seat map view).
     */
    @MessageMapping("/seats/{eventId}/status")
    public void getSeatStatus(@DestinationVariable String eventId, Principal principal) {
        Map<String, String> lockedSeats = seatLockService.getLockedSeats(UUID.fromString(eventId));

        if (principal != null) {
            messagingTemplate.convertAndSendToUser(
                    principal.getName(),
                    "/queue/seat-status",
                    Map.of(
                            "type", "SEAT_STATUS",
                            "lockedSeats", lockedSeats
                    )
            );
        }
    }
}
