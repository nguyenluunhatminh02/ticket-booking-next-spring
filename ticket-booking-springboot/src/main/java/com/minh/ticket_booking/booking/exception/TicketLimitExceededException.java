package com.minh.ticket_booking.booking.exception;

import org.springframework.http.HttpStatus;

public class TicketLimitExceededException extends BookingException {
    private final int maxAllowed;
    private final int currentCount;

    public TicketLimitExceededException(int maxAllowed, int currentCount) {
        super(String.format("Ticket limit exceeded. Max allowed: %d, already purchased: %d", maxAllowed, currentCount),
                HttpStatus.CONFLICT, "TICKET_LIMIT_EXCEEDED");
        this.maxAllowed = maxAllowed;
        this.currentCount = currentCount;
    }

    public int getMaxAllowed() { return maxAllowed; }
    public int getCurrentCount() { return currentCount; }
}
