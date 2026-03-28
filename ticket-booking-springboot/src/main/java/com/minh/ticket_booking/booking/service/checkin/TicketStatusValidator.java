package com.minh.ticket_booking.booking.service.checkin;

import com.minh.ticket_booking.booking.entity.Ticket;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Validates ticket status (USED, CANCELLED, EXPIRED).
 * First in the chain — rejects tickets that are not in a valid state.
 */
@Component
@Order(1)
public class TicketStatusValidator implements CheckInValidator {

    @Override
    public String validate(Ticket ticket) {
        return switch (ticket.getStatus()) {
            case USED -> "Ticket already used";
            case CANCELLED -> "Ticket has been cancelled";
            case EXPIRED -> "Ticket has expired";
            default -> null; // passes validation
        };
    }
}
