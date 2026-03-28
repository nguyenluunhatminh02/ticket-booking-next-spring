package com.minh.ticket_booking.booking.service.payment;

import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.exception.PaymentException;
import com.minh.ticket_booking.booking.repository.PaymentRepository;
import com.minh.ticket_booking.booking.service.ReservationService;
import com.stripe.model.PaymentIntent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Handles payment provider callbacks (PayOS, PayPal capture, Stripe frontend confirm).
 * Extracted from PaymentService (Facade pattern) — single responsibility for callbacks.
 */
@Slf4j
@Service
public class PaymentCallbackService {

    private final PaymentRepository paymentRepository;
    private final ReservationService reservationService;
    private final PostPaymentService postPaymentService;
    private final PaypalPaymentStrategy paypalStrategy;
    private final Map<PaymentProvider, PaymentProviderStrategy> strategies;

    public PaymentCallbackService(PaymentRepository paymentRepository,
                                   ReservationService reservationService,
                                   PostPaymentService postPaymentService,
                                   PaypalPaymentStrategy paypalStrategy,
                                   List<PaymentProviderStrategy> strategyList) {
        this.paymentRepository = paymentRepository;
        this.reservationService = reservationService;
        this.postPaymentService = postPaymentService;
        this.paypalStrategy = paypalStrategy;
        this.strategies = strategyList.stream()
                .collect(Collectors.toMap(PaymentProviderStrategy::getProvider, Function.identity()));
    }

    // === PAYPAL CAPTURE ===

    @Transactional
    public PaymentResponse capturePaypalOrder(String orderId) {
        Payment payment = paymentRepository.findByProviderPaymentId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "orderId", orderId));

        if (payment.getStatus() == PaymentStatus.COMPLETED) {
            throw PaymentException.alreadyPaid();
        }

        try {
            com.paypal.orders.Order order = paypalStrategy.captureOrder(orderId);
            if ("COMPLETED".equals(order.status())) {
                postPaymentService.completePayment(payment);
                log.info("PayPal payment captured: {} -> reservation confirmed: {}",
                        payment.getId(), payment.getReservation().getId());
            } else {
                payment.setStatus(PaymentStatus.FAILED);
                payment.setFailureReason("PayPal capture status: " + order.status());
                paymentRepository.save(payment);
            }
        } catch (Exception e) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(e.getMessage());
            paymentRepository.save(payment);
            throw PaymentException.paypalError(e.getMessage());
        }

        return paypalStrategy.buildResponse(payment);
    }

    // === PAYOS CALLBACK ===

    @Transactional
    public PaymentResponse handlePayosCallback(String orderCode, String status) {
        Payment payment = paymentRepository.findByProviderPaymentId(orderCode)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "orderCode", orderCode));

        if (payment.getStatus() == PaymentStatus.COMPLETED) {
            return PaymentResponse.builder()
                    .id(payment.getId())
                    .reservationId(payment.getReservation().getId())
                    .status(payment.getStatus())
                    .build();
        }

        // Verify the actual payment status with PayOS API
        PaymentProviderStrategy strategy = strategies.get(PaymentProvider.PAYOS);
        String verifiedStatus = status;
        if (strategy instanceof PayosPaymentStrategy payosStrategy) {
            String apiStatus = payosStrategy.verifyPaymentStatus(orderCode);
            if (apiStatus != null) {
                verifiedStatus = apiStatus;
                log.info("PayOS callback: redirect status={}, verified API status={}", status, apiStatus);
            } else {
                log.warn("PayOS callback: could not verify status via API, falling back to redirect status={}", status);
            }
        }

        if ("success".equalsIgnoreCase(verifiedStatus) || "PAID".equalsIgnoreCase(verifiedStatus)) {
            postPaymentService.completePayment(payment);
            log.info("PayOS payment succeeded: {} -> reservation confirmed: {}",
                    payment.getId(), payment.getReservation().getId());
        } else {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("PayOS status: " + verifiedStatus);
            paymentRepository.save(payment);
        }

        return strategy != null ? strategy.buildResponse(payment) : PaymentResponse.builder()
                .id(payment.getId())
                .reservationId(payment.getReservation().getId())
                .status(payment.getStatus())
                .build();
    }

    // === STRIPE CONFIRM FROM FRONTEND ===

    @Transactional
    public PaymentResponse confirmStripePayment(String paymentIntentId, UUID reservationId, UUID userId) {
        Payment payment = paymentRepository.findByProviderPaymentId(paymentIntentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "paymentIntentId", paymentIntentId));

        if (!payment.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized", HttpStatus.FORBIDDEN);
        }

        if (payment.getStatus() == PaymentStatus.COMPLETED) {
            PaymentProviderStrategy strategy = strategies.get(PaymentProvider.STRIPE);
            return strategy != null ? strategy.buildResponse(payment) : buildGenericResponse(payment);
        }

        // Verify with Stripe API
        try {
            PaymentIntent intent = PaymentIntent.retrieve(paymentIntentId);
            if ("succeeded".equals(intent.getStatus())) {
                postPaymentService.completePayment(payment);
                log.info("Stripe payment confirmed via frontend: {} -> reservation confirmed: {}",
                        payment.getId(), payment.getReservation().getId());
            } else if ("requires_payment_method".equals(intent.getStatus())
                    || "canceled".equals(intent.getStatus())) {
                payment.setStatus(PaymentStatus.FAILED);
                payment.setFailureReason("Payment " + intent.getStatus());
                paymentRepository.save(payment);
            } else {
                log.info("Stripe payment {} status is '{}' — not yet succeeded",
                        paymentIntentId, intent.getStatus());
            }
        } catch (com.stripe.exception.StripeException e) {
            log.error("Failed to verify Stripe payment {}: {}", paymentIntentId, e.getMessage());
            throw new BookingException("Failed to verify payment with Stripe", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        PaymentProviderStrategy strategy = strategies.get(PaymentProvider.STRIPE);
        return strategy != null ? strategy.buildResponse(payment) : buildGenericResponse(payment);
    }

    private PaymentResponse buildGenericResponse(Payment payment) {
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
