package com.minh.ticket_booking.booking.exception;

import org.springframework.http.HttpStatus;

public class QueueException extends BookingException {
    public QueueException(String message) {
        super(message, HttpStatus.BAD_REQUEST, "QUEUE_ERROR");
    }

    public QueueException(String message, HttpStatus status) {
        super(message, status, "QUEUE_ERROR");
    }

    public static QueueException alreadyInQueue() {
        return new QueueException("You are already in the queue for this event", HttpStatus.CONFLICT);
    }

    public static QueueException notYourTurn() {
        return new QueueException("It is not your turn yet. Please wait in the queue.", HttpStatus.FORBIDDEN);
    }

    public static QueueException queueTokenExpired() {
        return new QueueException("Your queue slot has expired", HttpStatus.GONE);
    }
}
