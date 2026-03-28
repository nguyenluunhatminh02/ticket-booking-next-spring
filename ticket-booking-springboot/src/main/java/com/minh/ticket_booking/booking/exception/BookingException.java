package com.minh.ticket_booking.booking.exception;

import org.springframework.http.HttpStatus;

public class BookingException extends RuntimeException {
    private final HttpStatus status;
    private final String errorCode;

    public BookingException(String message) {
        super(message);
        this.status = HttpStatus.BAD_REQUEST;
        this.errorCode = "BOOKING_ERROR";
    }

    public BookingException(String message, HttpStatus status) {
        super(message);
        this.status = status;
        this.errorCode = "BOOKING_ERROR";
    }

    public BookingException(String message, HttpStatus status, String errorCode) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() { return status; }
    public String getErrorCode() { return errorCode; }
}
