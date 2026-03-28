package com.minh.ticket_booking.booking.service.payment;

import com.minh.ticket_booking.booking.config.StripeProperties;
import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import com.minh.ticket_booking.booking.exception.PaymentException;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StripePaymentStrategy implements PaymentProviderStrategy {

    private final StripeProperties stripeProperties;

    @PostConstruct
    public void init() {
        if (isAvailable()) {
            Stripe.apiKey = stripeProperties.getSecretKey();
            log.info("Stripe payment provider initialized");
        } else {
            log.warn("Stripe API key not configured — Stripe payments unavailable");
        }
    }

    @Override
    public PaymentProvider getProvider() {
        return PaymentProvider.STRIPE;
    }

    @Override
    public boolean isAvailable() {
        return stripeProperties.getSecretKey() != null
                && !stripeProperties.getSecretKey().isBlank();
    }

    @Override
    @CircuitBreaker(name = "stripe")
    @Retry(name = "stripe")
    public Payment createPayment(Reservation reservation, Payment payment) {
        try {
            // Use payment.getAmount() (final amount after coupon discounts), not reservation.getTotalAmount()
            long amountInCents = payment.getAmount().movePointRight(2).longValue();

            PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                    .setAmount(amountInCents)
                    .setCurrency(reservation.getCurrency().toLowerCase())
                    .putMetadata("reservation_id", reservation.getId().toString())
                    .putMetadata("user_id", payment.getUser().getId().toString())
                    .setAutomaticPaymentMethods(
                            PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                                    .setEnabled(true).build())
                    .build();

            PaymentIntent paymentIntent = PaymentIntent.create(params);

            payment.setProviderPaymentId(paymentIntent.getId());
            payment.setProviderClientSecret(paymentIntent.getClientSecret());
            return payment;

        } catch (StripeException e) {
            log.error("Stripe error for reservation {}: {}", reservation.getId(), e.getMessage());
            throw PaymentException.stripeError(e.getMessage());
        }
    }

    @Override
    public PaymentResponse buildResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .reservationId(payment.getReservation().getId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .provider(payment.getProvider())
                .status(payment.getStatus())
                .clientSecret(payment.getProviderClientSecret())
                .completedAt(payment.getCompletedAt())
                .createdAt(payment.getCreatedAt())
                .build();
    }

    @Override
    @CircuitBreaker(name = "stripe")
    @Retry(name = "stripe")
    public void refundPayment(Payment payment) {
        try {
            RefundCreateParams params = RefundCreateParams.builder()
                    .setPaymentIntent(payment.getProviderPaymentId())
                    .build();
            Refund refund = Refund.create(params);
            log.info("Stripe refund created: {} for payment {}", refund.getId(), payment.getId());
        } catch (StripeException e) {
            log.error("Stripe refund error for payment {}: {}", payment.getId(), e.getMessage());
            throw PaymentException.stripeError("Refund failed: " + e.getMessage());
        }
    }
}
