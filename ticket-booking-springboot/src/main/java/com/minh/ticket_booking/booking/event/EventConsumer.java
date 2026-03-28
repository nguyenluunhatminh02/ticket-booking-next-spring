package com.minh.ticket_booking.booking.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.service.EmailService;
import com.minh.ticket_booking.booking.config.KafkaConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Kafka Event Consumer — handles domain events asynchronously.
 * Implements the Observer pattern for event-driven processing:
 * - Email notifications (payment success/failure, refund, ticket confirmation)
 * - Analytics / audit logging
 * - Cross-service data synchronization
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EventConsumer {

    private final ObjectMapper objectMapper;
    private final EmailService emailService;

    // ─── Ticket Booked ───────────────────────────────────────

    @KafkaListener(topics = KafkaConfig.TOPIC_TICKET_BOOKED, groupId = "ticket-analytics")
    public void handleTicketBooked(String message) {
        try {
            var event = objectMapper.readValue(message, KafkaEvents.TicketBookedEvent.class);
            log.info("[ANALYTICS] Ticket booked: code={}, event={}, user={}, tier={}, price={}{}",
                    event.getTicketCode(), event.getEventName(), event.getUserEmail(),
                    event.getTierName(), event.getPrice(), event.getCurrency());
            // TODO: Persist to analytics database, update dashboards, etc.
        } catch (Exception e) {
            log.error("Failed to process ticket.booked event: {}", e.getMessage(), e);
        }
    }

    // ─── Payment Completed ───────────────────────────────────

    @KafkaListener(topics = KafkaConfig.TOPIC_PAYMENT_COMPLETED, groupId = "payment-analytics")
    public void handlePaymentCompleted(String message) {
        try {
            var event = objectMapper.readValue(message, KafkaEvents.PaymentCompletedEvent.class);
            log.info("[ANALYTICS] Payment completed: id={}, method={}, amount={}{}, txn={}",
                    event.getPaymentId(), event.getPaymentMethod(),
                    event.getAmount(), event.getCurrency(), event.getTransactionId());

            // Send payment success email
            if (event.getUserEmail() != null) {
                emailService.sendPaymentSuccessEmail(
                        event.getUserEmail(),
                        event.getUserEmail().split("@")[0],
                        Map.of(
                                "eventName", event.getEventName() != null ? event.getEventName() : "Your Event",
                                "paymentMethod", event.getPaymentMethod() != null ? event.getPaymentMethod() : "Card",
                                "transactionId", event.getTransactionId() != null ? event.getTransactionId() : "N/A",
                                "amount", event.getAmount().toPlainString(),
                                "currency", event.getCurrency() != null ? event.getCurrency() : "USD",
                                "paymentDate", formatInstant(event.getTimestamp())
                        )
                );
            }
        } catch (Exception e) {
            log.error("Failed to process payment.completed event: {}", e.getMessage(), e);
        }
    }

    // ─── Payment Failed ──────────────────────────────────────

    @KafkaListener(topics = KafkaConfig.TOPIC_PAYMENT_FAILED, groupId = "payment-analytics")
    public void handlePaymentFailed(String message) {
        try {
            var event = objectMapper.readValue(message, KafkaEvents.PaymentFailedEvent.class);
            log.warn("[ANALYTICS] Payment failed: id={}, method={}, reason={}",
                    event.getPaymentId(), event.getPaymentMethod(), event.getFailureReason());

            // Send payment failed email
            if (event.getUserEmail() != null) {
                emailService.sendPaymentFailedEmail(
                        event.getUserEmail(),
                        event.getUserEmail().split("@")[0],
                        Map.of(
                                "eventName", event.getEventName() != null ? event.getEventName() : "Your Event",
                                "paymentMethod", event.getPaymentMethod() != null ? event.getPaymentMethod() : "Card",
                                "failureReason", event.getFailureReason() != null ? event.getFailureReason() : "Payment was declined"
                        )
                );
            }
        } catch (Exception e) {
            log.error("Failed to process payment.failed event: {}", e.getMessage(), e);
        }
    }

    // ─── Check-in Completed ──────────────────────────────────

    @KafkaListener(topics = KafkaConfig.TOPIC_CHECKIN_COMPLETED, groupId = "checkin-analytics")
    public void handleCheckInCompleted(String message) {
        try {
            var event = objectMapper.readValue(message, KafkaEvents.CheckInCompletedEvent.class);
            if (event.isSuccessful()) {
                log.info("[ANALYTICS] Check-in success: ticket={}, event={}, attendee={}",
                        event.getTicketCode(), event.getEventName(), event.getAttendeeName());
            } else {
                log.warn("[ANALYTICS] Check-in failed: ticket={}, reason={}",
                        event.getTicketCode(), event.getFailureReason());
            }
            // TODO: Update real-time attendance dashboards via WebSocket
        } catch (Exception e) {
            log.error("Failed to process checkin.completed event: {}", e.getMessage(), e);
        }
    }

    // ─── Reservation Created ─────────────────────────────────

    @KafkaListener(topics = KafkaConfig.TOPIC_RESERVATION_CREATED, groupId = "reservation-analytics")
    public void handleReservationCreated(String message) {
        try {
            var event = objectMapper.readValue(message, KafkaEvents.ReservationCreatedEvent.class);
            log.info("[ANALYTICS] Reservation created: id={}, event={}, tier={}, qty={}, total={}{}",
                    event.getReservationId(), event.getEventName(), event.getTierName(),
                    event.getQuantity(), event.getTotalAmount(), event.getCurrency());
        } catch (Exception e) {
            log.error("Failed to process reservation.created event: {}", e.getMessage(), e);
        }
    }

    // ─── Reservation Expired ─────────────────────────────────

    @KafkaListener(topics = KafkaConfig.TOPIC_RESERVATION_EXPIRED, groupId = "reservation-analytics")
    public void handleReservationExpired(String message) {
        try {
            var event = objectMapper.readValue(message, KafkaEvents.ReservationExpiredEvent.class);
            log.info("[ANALYTICS] Reservation expired: id={}, event={}, tier={}, qty={}",
                    event.getReservationId(), event.getEventId(), event.getTierName(), event.getQuantity());
            // TODO: Ticket availability restored notification
        } catch (Exception e) {
            log.error("Failed to process reservation.expired event: {}", e.getMessage(), e);
        }
    }

    // ─── User Registered ─────────────────────────────────────

    @KafkaListener(topics = KafkaConfig.TOPIC_USER_REGISTERED, groupId = "user-analytics")
    public void handleUserRegistered(String message) {
        try {
            var event = objectMapper.readValue(message, KafkaEvents.UserRegisteredEvent.class);
            log.info("[ANALYTICS] User registered: id={}, email={}, name={} {}",
                    event.getUserId(), event.getEmail(), event.getFirstName(), event.getLastName());
            // TODO: Send welcome email, initialize user preferences
        } catch (Exception e) {
            log.error("Failed to process user.registered event: {}", e.getMessage(), e);
        }
    }

    // ─── Notification ────────────────────────────────────────

    @KafkaListener(topics = KafkaConfig.TOPIC_NOTIFICATION, groupId = "notification-service")
    public void handleNotification(String message) {
        try {
            var event = objectMapper.readValue(message, KafkaEvents.NotificationEvent.class);
            log.info("[NOTIFICATION] type={}, to={}, subject={}",
                    event.getType(), event.getRecipientEmail(), event.getSubject());

            // Dispatch email via EmailService
            if ("EMAIL".equals(event.getType()) && event.getRecipientEmail() != null) {
                emailService.sendPlainEmail(event.getRecipientEmail(), event.getSubject(), event.getBody());
            }
        } catch (Exception e) {
            log.error("Failed to process notification event: {}", e.getMessage(), e);
        }
    }

    private String formatInstant(Instant instant) {
        if (instant == null) return "N/A";
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                .withZone(ZoneId.systemDefault())
                .format(instant);
    }
}
