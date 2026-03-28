package com.minh.ticket_booking.booking.exception;

import org.springframework.http.HttpStatus;

public class SeatUnavailableException extends BookingException {
    public SeatUnavailableException(String message) {
        super(message, HttpStatus.CONFLICT, "SEAT_UNAVAILABLE");
    }

    public static SeatUnavailableException noSeatsAvailable() {
        return new SeatUnavailableException("No seats available for the requested tier");
    }

    public static SeatUnavailableException seatAlreadyTaken(String seatLabel) {
        return new SeatUnavailableException("Seat " + seatLabel + " is no longer available");
    }
}
