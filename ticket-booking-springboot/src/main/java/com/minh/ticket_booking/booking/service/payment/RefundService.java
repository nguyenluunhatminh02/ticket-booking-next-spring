package com.minh.ticket_booking.booking.service.payment;

import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.service.EmailService;
import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.exception.PaymentException;
import com.minh.ticket_booking.booking.repository.PaymentRepository;
import com.minh.ticket_booking.booking.repository.ReservationRepository;
import com.minh.ticket_booking.booking.service.ReservationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Handles payment refund operations.
 * Extracted from PaymentService (Facade pattern) — single responsibility for refunds.
 */
@Slf4j
@Service
public class RefundService {

    private final PaymentRepository paymentRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationService reservationService;
    private final EmailService emailService;
    private final Map<PaymentProvider, PaymentProviderStrategy> strategies;

    public RefundService(PaymentRepository paymentRepository,
                         ReservationRepository reservationRepository,
                         ReservationService reservationService,
                         EmailService emailService,
                         List<PaymentProviderStrategy> strategyList) {
        this.paymentRepository = paymentRepository;
        this.reservationRepository = reservationRepository;
        this.reservationService = reservationService;
        this.emailService = emailService;
        this.strategies = strategyList.stream()
                .collect(Collectors.toMap(PaymentProviderStrategy::getProvider, Function.identity()));
    }

    @Transactional
    public PaymentResponse refundPayment(UUID reservationId, UUID userId) {
        Reservation reservation = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", "id", reservationId));

        if (!reservation.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized to refund this reservation", HttpStatus.FORBIDDEN);
        }

        if (reservation.getStatus() != ReservationStatus.CONFIRMED) {
            throw new BookingException("Only CONFIRMED reservations can be refunded", HttpStatus.BAD_REQUEST);
        }

        // Find the completed payment
        List<Payment> completedPayments = paymentRepository.findByReservationIdAndStatusIn(
                reservationId, List.of(PaymentStatus.COMPLETED));
        if (completedPayments.isEmpty()) {
            throw new PaymentException("No completed payment found for this reservation", HttpStatus.NOT_FOUND);
        }

        Payment payment = completedPayments.getFirst();

        // Process refund via provider strategy
        try {
            PaymentProvider provider = PaymentProvider.valueOf(payment.getProvider().toUpperCase());
            PaymentProviderStrategy strategy = strategies.get(provider);
            if (strategy == null) {
                throw new BookingException("Payment provider not found: " + provider, HttpStatus.INTERNAL_SERVER_ERROR);
            }
            strategy.refundPayment(payment);
        } catch (BookingException e) {
            throw e;
        } catch (Exception e) {
            log.error("Refund failed for payment {}: {}", payment.getId(), e.getMessage());
            throw new BookingException("Refund processing failed: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }

        // Update payment status
        payment.setStatus(PaymentStatus.REFUNDED);
        paymentRepository.save(payment);

        // Release the reservation
        reservationService.releaseReservation(reservation);

        log.info("Payment {} refunded for reservation {}. Seats released.", payment.getId(), reservationId);

        // Send refund email
        try {
            var user = reservation.getUser();
            emailService.sendRefundProcessedEmail(
                    user.getEmail(),
                    user.getFirstName() != null ? user.getFirstName() : user.getEmail().split("@")[0],
                    java.util.Map.of(
                            "eventName", reservation.getEvent() != null ? reservation.getEvent().getName() : "Your Event",
                            "paymentMethod", payment.getProvider() != null ? payment.getProvider() : "Card",
                            "amount", payment.getAmount().toPlainString(),
                            "currency", payment.getCurrency() != null ? payment.getCurrency() : "USD",
                            "refundDate", java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                                    .withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.now())
                    )
            );
        } catch (Exception e) {
            log.error("Failed to send refund email for payment {}: {}", payment.getId(), e.getMessage());
        }

        return PaymentResponse.builder()
                .id(payment.getId())
                .reservationId(payment.getReservation().getId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .provider(payment.getProvider())
                .status(payment.getStatus())
                .completedAt(payment.getCompletedAt())
                .createdAt(payment.getCreatedAt())
                .build();
    }
}
