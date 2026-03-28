package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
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
import com.minh.ticket_booking.booking.service.payment.PaymentCallbackService;
import com.minh.ticket_booking.booking.service.payment.PaymentProviderStrategy;
import com.minh.ticket_booking.booking.service.payment.RefundService;
import com.minh.ticket_booking.booking.service.payment.WebhookProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Payment Facade — orchestrates payment initiation and delegates
 * webhooks, callbacks, refunds, and post-payment processing to focused services.
 *
 * Design patterns applied:
 * - Facade: simplifies the complex payment subsystem
 * - Strategy: delegates to PaymentProviderStrategy implementations
 * - Observer: publishes Kafka events via PostPaymentService
 */
@Slf4j
@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationService reservationService;
    private final Map<PaymentProvider, PaymentProviderStrategy> strategies;

    // Facade delegates
    private final WebhookProcessor webhookProcessor;
    private final PaymentCallbackService callbackService;
    private final RefundService refundService;

    public PaymentService(PaymentRepository paymentRepository,
                          ReservationRepository reservationRepository,
                          ReservationService reservationService,
                          List<PaymentProviderStrategy> strategyList,
                          WebhookProcessor webhookProcessor,
                          PaymentCallbackService callbackService,
                          RefundService refundService) {
        this.paymentRepository = paymentRepository;
        this.reservationRepository = reservationRepository;
        this.reservationService = reservationService;
        this.webhookProcessor = webhookProcessor;
        this.callbackService = callbackService;
        this.refundService = refundService;
        this.strategies = strategyList.stream()
                .collect(Collectors.toMap(PaymentProviderStrategy::getProvider, Function.identity()));
    }

    // === GET AVAILABLE PROVIDERS ===

    public List<Map<String, Object>> getAvailableProviders() {
        return strategies.values().stream()
                .filter(PaymentProviderStrategy::isAvailable)
                .map(s -> {
                    Map<String, Object> info = new LinkedHashMap<>();
                    info.put("provider", s.getProvider().name());
                    info.put("displayName", getDisplayName(s.getProvider()));
                    return info;
                })
                .sorted(Comparator.comparing(m -> m.get("provider").toString()))
                .toList();
    }

    private String getDisplayName(PaymentProvider p) {
        return switch (p) {
            case STRIPE -> "Stripe (Credit/Debit Card)";
            case PAYPAL -> "PayPal";
            case PAYOS -> "PayOS (Vietnam Banks/E-wallets)";
        };
    }

    // === INITIATE PAYMENT ===

    @Transactional
    public PaymentResponse initiatePayment(UUID reservationId, PaymentProvider provider, User user) {
        Reservation reservation = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", "id", reservationId));

        if (!reservation.getUser().getId().equals(user.getId())) {
            throw new BookingException("Not authorized to pay for this reservation", HttpStatus.FORBIDDEN);
        }

        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            throw new BookingException("Reservation is already confirmed", HttpStatus.BAD_REQUEST);
        }

        if (reservation.getStatus() == ReservationStatus.CANCELLED || reservation.getStatus() == ReservationStatus.EXPIRED) {
            boolean reactivated = reservationService.reactivateReservation(reservation);
            if (!reactivated) {
                throw new BookingException(
                        "Reservation has expired and seats are no longer available. Please create a new reservation.",
                        HttpStatus.CONFLICT);
            }
            log.info("Reactivated expired reservation {} for payment", reservationId);
        } else if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new BookingException("Reservation is not in a payable status", HttpStatus.BAD_REQUEST);
        }

        reservationService.extendExpiry(reservation, 10);

        List<Payment> existingPayments = paymentRepository.findByReservationIdAndStatusIn(
                reservationId, List.of(PaymentStatus.PENDING, PaymentStatus.COMPLETED));
        if (!existingPayments.isEmpty()) {
            Payment existing = existingPayments.getFirst();
            if (existing.getStatus() == PaymentStatus.COMPLETED) {
                throw PaymentException.alreadyPaid();
            }
            if (existing.getProvider().equalsIgnoreCase(provider.name())) {
                PaymentProviderStrategy strategy = getStrategy(provider);
                return strategy.buildResponse(existing);
            }
            existing.setStatus(PaymentStatus.FAILED);
            existing.setFailureReason("Cancelled — switched to " + provider.name());
            paymentRepository.save(existing);
            log.info("Cancelled old {} payment for reservation {} — switching to {}",
                    existing.getProvider(), reservationId, provider);
        }

        PaymentProviderStrategy strategy = getStrategy(provider);

        Payment payment = Payment.builder()
                .reservation(reservation)
                .user(user)
                .amount(reservation.getFinalAmount())
                .currency(reservation.getCurrency())
                .provider(provider.name().toLowerCase())
                .status(PaymentStatus.PENDING)
                .build();

        payment = strategy.createPayment(reservation, payment);
        payment = paymentRepository.save(payment);

        log.info("Payment initiated via {}: {} for reservation {}", provider, payment.getId(), reservationId);
        return strategy.buildResponse(payment);
    }

    private PaymentProviderStrategy getStrategy(PaymentProvider provider) {
        PaymentProviderStrategy strategy = strategies.get(provider);
        if (strategy == null || !strategy.isAvailable()) {
            throw PaymentException.providerNotConfigured(provider.name());
        }
        return strategy;
    }

    // === DELEGATED OPERATIONS (Facade Pattern) ===

    @Transactional
    public PaymentResponse capturePaypalOrder(String orderId) {
        return callbackService.capturePaypalOrder(orderId);
    }

    @Transactional
    public void handleStripeWebhook(String payload, String sigHeader) {
        webhookProcessor.handleStripeWebhook(payload, sigHeader);
    }

    @Transactional
    public PaymentResponse handlePayosCallback(String orderCode, String status) {
        return callbackService.handlePayosCallback(orderCode, status);
    }

    @Transactional
    public void handlePayosWebhook(String payload) {
        webhookProcessor.handlePayosWebhook(payload);
    }

    @Transactional
    public void handlePaypalWebhook(String payload, Map<String, String> headers) {
        webhookProcessor.handlePaypalWebhook(payload, headers);
    }

    @Transactional
    public PaymentResponse confirmStripePayment(String paymentIntentId, UUID reservationId, UUID userId) {
        return callbackService.confirmStripePayment(paymentIntentId, reservationId, userId);
    }

    @Transactional
    public PaymentResponse refundPayment(UUID reservationId, UUID userId) {
        return refundService.refundPayment(reservationId, userId);
    }

    // === GET PAYMENT STATUS ===

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentStatus(UUID reservationId, UUID userId) {
        Payment payment = paymentRepository.findByReservationId(reservationId)
                .filter(p -> p.getUser().getId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "reservationId", reservationId));

        try {
            PaymentProviderStrategy strategy = strategies.get(
                    PaymentProvider.valueOf(payment.getProvider().toUpperCase()));
            if (strategy != null) {
                return strategy.buildResponse(payment);
            }
        } catch (IllegalArgumentException e) {
            log.warn("Unknown payment provider '{}' for payment {}", payment.getProvider(), payment.getId());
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
