package com.minh.ticket_booking.booking.exception;

import org.springframework.http.HttpStatus;

public class PaymentException extends BookingException {
    public PaymentException(String message) {
        super(message, HttpStatus.BAD_REQUEST, "PAYMENT_ERROR");
    }

    public PaymentException(String message, HttpStatus status) {
        super(message, status, "PAYMENT_ERROR");
    }

    public static PaymentException alreadyPaid() {
        return new PaymentException("Reservation has already been paid", HttpStatus.CONFLICT);
    }

    public static PaymentException stripeError(String detail) {
        return new PaymentException("Stripe error: " + detail);
    }

    public static PaymentException paypalError(String detail) {
        return new PaymentException("PayPal error: " + detail);
    }

    public static PaymentException payosError(String detail) {
        return new PaymentException("PayOS error: " + detail);
    }

    public static PaymentException providerNotConfigured(String provider) {
        return new PaymentException(provider + " is not configured. Please contact support.",
                HttpStatus.SERVICE_UNAVAILABLE);
    }
}
