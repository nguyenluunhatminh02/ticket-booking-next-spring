package com.minh.ticket_booking.booking.service.payment;

import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.event.EventProducer;
import com.minh.ticket_booking.booking.event.KafkaEvents;
import com.minh.ticket_booking.booking.repository.PaymentRepository;
import com.minh.ticket_booking.booking.service.ReservationService;
import com.minh.ticket_booking.booking.service.TicketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles post-payment operations: ticket issuance and Kafka event publishing.
 * Extracted from PaymentService (Facade pattern) for single-responsibility.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostPaymentService {

    private final ReservationService reservationService;
    private final TicketService ticketService;
    private final PaymentRepository paymentRepository;
    private final EventProducer eventProducer;

    /**
     * Complete payment flow: mark as completed, confirm reservation, issue tickets, publish events.
     */
    @Transactional
    public void completePayment(Payment payment) {
        payment.setStatus(PaymentStatus.COMPLETED);
        payment.setCompletedAt(java.time.Instant.now());
        paymentRepository.save(payment);

        reservationService.confirmReservation(payment.getReservation().getId());
        issueTicketsAfterPayment(payment);
        publishPaymentCompletedEvent(payment);
    }

    /**
     * Issue tickets for a completed payment.
     */
    public void issueTicketsAfterPayment(Payment payment) {
        try {
            Reservation reservation = paymentRepository.findById(payment.getId())
                    .map(Payment::getReservation)
                    .orElse(payment.getReservation());
            ticketService.issueTicketsForReservation(reservation);
        } catch (Exception e) {
            log.error("Failed to issue tickets for payment {}: {}", payment.getId(), e.getMessage());
            // Don't fail the payment flow if ticket issuance fails
        }
    }

    /**
     * Publish payment completion event to Kafka.
     */
    public void publishPaymentCompletedEvent(Payment payment) {
        try {
            Reservation reservation = payment.getReservation();
            eventProducer.publishPaymentCompleted(KafkaEvents.PaymentCompletedEvent.builder()
                    .paymentId(payment.getId())
                    .reservationId(reservation.getId())
                    .userId(reservation.getUser().getId())
                    .userEmail(reservation.getUser().getEmail())
                    .eventName(reservation.getEvent() != null ? reservation.getEvent().getName() : null)
                    .paymentMethod(payment.getProvider())
                    .amount(payment.getAmount())
                    .currency(payment.getCurrency())
                    .transactionId(payment.getProviderPaymentId())
                    .build());
        } catch (Exception e) {
            log.error("Failed to publish payment.completed Kafka event: {}", e.getMessage());
        }
    }

    /**
     * Publish payment failure event to Kafka.
     */
    public void publishPaymentFailedEvent(Payment payment) {
        try {
            eventProducer.publishPaymentFailed(KafkaEvents.PaymentFailedEvent.builder()
                    .paymentId(payment.getId())
                    .reservationId(payment.getReservation().getId())
                    .userId(payment.getReservation().getUser().getId())
                    .userEmail(payment.getReservation().getUser().getEmail())
                    .eventName(payment.getReservation().getEvent() != null ? payment.getReservation().getEvent().getName() : null)
                    .paymentMethod(payment.getProvider())
                    .failureReason(payment.getFailureReason())
                    .build());
        } catch (Exception e) {
            log.error("Failed to publish payment.failed Kafka event: {}", e.getMessage());
        }
    }
}
