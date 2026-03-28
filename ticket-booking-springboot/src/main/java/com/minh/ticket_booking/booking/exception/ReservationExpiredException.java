package com.minh.ticket_booking.booking.exception;

import org.springframework.http.HttpStatus;

public class ReservationExpiredException extends BookingException {
    public ReservationExpiredException() {
        super("Reservation has expired", HttpStatus.GONE, "RESERVATION_EXPIRED");
    }

    public ReservationExpiredException(String message) {
        super(message, HttpStatus.GONE, "RESERVATION_EXPIRED");
    }
}
