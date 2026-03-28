package com.minh.ticket_booking.booking.service.payment;

import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;

/**
 * Strategy interface for payment providers.
 * Each implementation handles a specific payment gateway.
 */
public interface PaymentProviderStrategy {

    /** Which provider this strategy handles */
    PaymentProvider getProvider();

    /** Whether this provider is configured and usable */
    boolean isAvailable();

    /**
     * Create a payment with the external provider.
     * Returns the saved Payment entity with providerPaymentId and providerClientSecret filled.
     */
    Payment createPayment(Reservation reservation, Payment payment);

    /**
     * Build the PaymentResponse from the saved payment, adding provider-specific URLs.
     */
    PaymentResponse buildResponse(Payment payment);

    /**
     * Process a refund with the external provider.
     * Default implementation throws UnsupportedOperationException.
     */
    default void refundPayment(Payment payment) {
        throw new UnsupportedOperationException("Refund not supported for provider: " + getProvider());
    }
}
