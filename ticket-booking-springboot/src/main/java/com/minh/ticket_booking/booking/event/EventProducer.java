package com.minh.ticket_booking.booking.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.booking.config.KafkaConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * Kafka Event Producer — publishes domain events to Kafka topics.
 * Uses the Observer pattern via Kafka for loose coupling between services.
 * When Kafka is not available, events are silently skipped (graceful degradation).
 */
@Service
@Slf4j
public class EventProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public EventProducer(@Autowired(required = false) KafkaTemplate<String, String> kafkaTemplate,
                         ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        if (kafkaTemplate == null) {
            log.info("Kafka is not configured — events will be logged only (no-op mode)");
        }
    }

    // ─── Ticket Events ───────────────────────────────────────

    public void publishTicketBooked(KafkaEvents.TicketBookedEvent event) {
        publish(KafkaConfig.TOPIC_TICKET_BOOKED, event.getTicketCode(), event);
    }

    // ─── Payment Events ──────────────────────────────────────

    public void publishPaymentCompleted(KafkaEvents.PaymentCompletedEvent event) {
        publish(KafkaConfig.TOPIC_PAYMENT_COMPLETED, event.getPaymentId().toString(), event);
    }

    public void publishPaymentFailed(KafkaEvents.PaymentFailedEvent event) {
        publish(KafkaConfig.TOPIC_PAYMENT_FAILED, event.getPaymentId().toString(), event);
    }

    // ─── Check-in Events ─────────────────────────────────────

    public void publishCheckInCompleted(KafkaEvents.CheckInCompletedEvent event) {
        publish(KafkaConfig.TOPIC_CHECKIN_COMPLETED, event.getTicketCode(), event);
    }

    // ─── Reservation Events ──────────────────────────────────

    public void publishReservationCreated(KafkaEvents.ReservationCreatedEvent event) {
        publish(KafkaConfig.TOPIC_RESERVATION_CREATED, event.getReservationId().toString(), event);
    }

    public void publishReservationExpired(KafkaEvents.ReservationExpiredEvent event) {
        publish(KafkaConfig.TOPIC_RESERVATION_EXPIRED, event.getReservationId().toString(), event);
    }

    // ─── User Events ─────────────────────────────────────────

    public void publishUserRegistered(KafkaEvents.UserRegisteredEvent event) {
        publish(KafkaConfig.TOPIC_USER_REGISTERED, event.getUserId().toString(), event);
    }

    // ─── Notification Events ─────────────────────────────────

    public void publishNotification(KafkaEvents.NotificationEvent event) {
        publish(KafkaConfig.TOPIC_NOTIFICATION, event.getRecipientEmail(), event);
    }

    // ─── Core Publish Method ─────────────────────────────────

    private <T> void publish(String topic, String key, T event) {
        if (kafkaTemplate == null) {
            log.debug("Kafka disabled — skipping event: topic={}, key={}", topic, key);
            return;
        }
        try {
            String payload = objectMapper.writeValueAsString(event);
            CompletableFuture<SendResult<String, String>> future = kafkaTemplate.send(topic, key, payload);

            future.whenComplete((result, ex) -> {
                if (ex != null) {
                    log.error("Failed to send Kafka event to topic={}, key={}: {}",
                            topic, key, ex.getMessage(), ex);
                } else {
                    log.debug("Kafka event sent: topic={}, key={}, offset={}",
                            topic, key, result.getRecordMetadata().offset());
                }
            });
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize Kafka event for topic={}: {}", topic, e.getMessage(), e);
        }
    }
}
