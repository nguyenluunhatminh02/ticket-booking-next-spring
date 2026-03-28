package com.minh.ticket_booking.booking.service.saga;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.SagaStep;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.repository.PaymentRepository;
import com.minh.ticket_booking.booking.service.PaymentService;
import com.minh.ticket_booking.booking.service.payment.PostPaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Saga Step 2: Process Payment
 *
 * Execute: Initiates payment and simulates completion for saga testing.
 *          In production, payment is async (webhook-driven). For saga testing,
 *          the STRIPE_TEST provider auto-completes.
 * Compensate: Marks payment as REFUNDED and publishes failure event.
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class ProcessPaymentStepHandler implements SagaStepHandler {

    public static final String STEP_NAME = "PROCESS_PAYMENT";

    private final PaymentService paymentService;
    private final PaymentRepository paymentRepository;
    private final PostPaymentService postPaymentService;
    private final UserRepository userRepository;

    @Override
    public String getStepName() {
        return STEP_NAME;
    }

    @Override
    public void execute(BookingSaga saga, SagaStep step) {
        if (saga.getReservationId() == null) {
            throw new RuntimeException("No reservation ID — cannot process payment");
        }

        User user = userRepository.findById(saga.getUserId())
                .orElseThrow(() -> new RuntimeException("User not found: " + saga.getUserId()));

        // Initiate payment using the facade
        PaymentResponse response = paymentService.initiatePayment(
                saga.getReservationId(), PaymentProvider.STRIPE, user);

        saga.setPaymentId(response.getId());
        step.setResponse("Payment initiated: " + response.getId() + " status=" + response.getStatus());

        // For saga flow: simulate synchronous payment completion
        // In production, this is handled by webhooks asynchronously
        List<Payment> payments = paymentRepository.findByReservationIdAndStatusIn(
                saga.getReservationId(), List.of(PaymentStatus.PENDING));
        if (payments.isEmpty()) {
            throw new RuntimeException("No pending payment found for reservation: " + saga.getReservationId());
        }
        Payment payment = payments.getFirst();

        postPaymentService.completePayment(payment);

        log.info("Saga {} — Step PROCESS_PAYMENT completed: paymentId={}", saga.getId(), response.getId());
    }

    @Override
    public void compensate(BookingSaga saga, SagaStep step) {
        if (saga.getPaymentId() == null) {
            log.info("Saga {} — No payment to compensate", saga.getId());
            return;
        }

        try {
            List<Payment> payments = paymentRepository.findByReservationIdAndStatusIn(
                    saga.getReservationId(), List.of(PaymentStatus.COMPLETED, PaymentStatus.PENDING));

            for (Payment payment : payments) {
                payment.setStatus(PaymentStatus.REFUNDED);
                payment.setFailureReason("Saga compensation — refunded due to later step failure");
                paymentRepository.save(payment);
                postPaymentService.publishPaymentFailedEvent(payment);
            }

            log.info("Saga {} — COMPENSATED: Payment {} refunded", saga.getId(), saga.getPaymentId());
        } catch (Exception e) {
            log.error("Saga {} — Compensation failed for payment {}: {}",
                    saga.getId(), saga.getPaymentId(), e.getMessage());
            throw new RuntimeException("Payment compensation failed: " + e.getMessage(), e);
        }
    }
}
