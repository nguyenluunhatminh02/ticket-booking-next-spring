package com.minh.ticket_booking.booking.service.notification;

import com.minh.ticket_booking.auth.service.EmailService;
import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.Ticket;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Email notification strategy — sends notifications via SMTP.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailNotificationStrategy implements NotificationStrategy {

    private final EmailService emailService;

    @Override
    public String getChannel() {
        return "EMAIL";
    }

    @Override
    public boolean isAvailable() {
        return true; // Email is always available
    }

    @Override
    public void sendBookingConfirmation(Reservation reservation) {
        try {
            String email = reservation.getUser().getEmail();
            String subject = "Booking Confirmed — " + reservation.getEvent().getName();
            String body = buildBookingEmail(reservation);
            emailService.sendPlainEmail(email, subject, body);
            log.info("Email booking confirmation sent to {}", email);
        } catch (Exception e) {
            log.error("Failed to send email booking confirmation: {}", e.getMessage());
        }
    }

    @Override
    public void sendTicketIssued(Ticket ticket) {
        try {
            String email = ticket.getUser().getEmail();
            String subject = "Your Ticket — " + ticket.getEvent().getName();
            String body = "Your ticket " + ticket.getTicketCode() + " has been issued. "
                    + "Tier: " + ticket.getTierName()
                    + (ticket.getSeatLabel() != null ? " | Seat: " + ticket.getSeatLabel() : "");
            emailService.sendPlainEmail(email, subject, body);
            log.info("Email ticket notification sent to {}", email);
        } catch (Exception e) {
            log.error("Failed to send email ticket notification: {}", e.getMessage());
        }
    }

    @Override
    public void sendSagaUpdate(BookingSaga saga) {
        log.info("Email saga update for saga {} — status: {}", saga.getId(), saga.getStatus());
        // Saga updates are typically logged, not emailed in real-time
    }

    private String buildBookingEmail(Reservation reservation) {
        return String.format(
                "Your booking for %s has been confirmed!\n\nReservation ID: %s\nTickets: %d\nTotal: %s %s\n\nThank you for your purchase!",
                reservation.getEvent().getName(),
                reservation.getId(),
                reservation.getTicketCount(),
                reservation.getTotalAmount(),
                reservation.getCurrency()
        );
    }
}
