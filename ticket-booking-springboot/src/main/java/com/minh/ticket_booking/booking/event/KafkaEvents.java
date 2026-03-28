package com.minh.ticket_booking.booking.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Kafka event DTOs for asynchronous event-driven communication.
 * Uses the Event Carried State Transfer pattern.
 */
public final class KafkaEvents {

    private KafkaEvents() {}

    // ─── Ticket Events ───────────────────────────────────────

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TicketBookedEvent {
        private UUID ticketId;
        private String ticketCode;
        private UUID eventId;
        private String eventName;
        private UUID userId;
        private String userEmail;
        private String tierName;
        private String seatLabel;
        private BigDecimal price;
        private String currency;
        @Builder.Default
        private Instant timestamp = Instant.now();
    }

    // ─── Payment Events ──────────────────────────────────────

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaymentCompletedEvent {
        private UUID paymentId;
        private UUID reservationId;
        private UUID userId;
        private String userEmail;
        private String eventName;
        private String paymentMethod;
        private BigDecimal amount;
        private String currency;
        private String transactionId;
        @Builder.Default
        private Instant timestamp = Instant.now();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaymentFailedEvent {
        private UUID paymentId;
        private UUID reservationId;
        private UUID userId;
        private String userEmail;
        private String eventName;
        private String paymentMethod;
        private String failureReason;
        @Builder.Default
        private Instant timestamp = Instant.now();
    }

    // ─── Check-in Events ─────────────────────────────────────

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CheckInCompletedEvent {
        private UUID checkInId;
        private String ticketCode;
        private UUID eventId;
        private String eventName;
        private UUID userId;
        private String attendeeName;
        private String tierName;
        private String seatLabel;
        private boolean successful;
        private String failureReason;
        @Builder.Default
        private Instant timestamp = Instant.now();
    }

    // ─── Reservation Events ──────────────────────────────────

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReservationCreatedEvent {
        private UUID reservationId;
        private UUID eventId;
        private String eventName;
        private UUID userId;
        private String userEmail;
        private String tierName;
        private int quantity;
        private BigDecimal totalAmount;
        private String currency;
        private Instant expiresAt;
        @Builder.Default
        private Instant timestamp = Instant.now();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReservationExpiredEvent {
        private UUID reservationId;
        private UUID eventId;
        private UUID userId;
        private int quantity;
        private String tierName;
        @Builder.Default
        private Instant timestamp = Instant.now();
    }

    // ─── User Events ─────────────────────────────────────────

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserRegisteredEvent {
        private UUID userId;
        private String email;
        private String firstName;
        private String lastName;
        @Builder.Default
        private Instant timestamp = Instant.now();
    }

    // ─── Notification Events ─────────────────────────────────

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationEvent {
        private String type; // EMAIL, PUSH, SMS
        private String recipientEmail;
        private String subject;
        private String body;
        private UUID referenceId;
        @Builder.Default
        private Instant timestamp = Instant.now();
    }
}
