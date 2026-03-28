package com.minh.ticket_booking.booking.service.notification;

import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.Ticket;

/**
 * Strategy interface for notification delivery channels.
 *
 * Design Pattern: Strategy
 *
 * Each implementation handles a different channel (Email, SMS, Push, In-App).
 * The NotificationDispatcher selects the appropriate strategy at runtime.
 */
public interface NotificationStrategy {

    /** Channel type identifier */
    String getChannel();

    /** Whether this channel is enabled/configured */
    boolean isAvailable();

    /** Send booking confirmation */
    void sendBookingConfirmation(Reservation reservation);

    /** Send ticket issued notification */
    void sendTicketIssued(Ticket ticket);

    /** Send saga status update */
    void sendSagaUpdate(BookingSaga saga);
}
