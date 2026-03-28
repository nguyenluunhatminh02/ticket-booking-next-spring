package com.minh.ticket_booking.booking.service.checkin;

import com.minh.ticket_booking.booking.entity.Ticket;

/**
 * Chain of Responsibility interface for check-in validation.
 * Each validator checks one aspect and returns a failure reason or null if valid.
 * Validators are ordered via @Order annotation.
 */
public interface CheckInValidator {

    /**
     * Validate the ticket for check-in.
     *
     * @param ticket the ticket to validate
     * @return failure reason string if invalid, or null if validation passes
     */
    String validate(Ticket ticket);
}
