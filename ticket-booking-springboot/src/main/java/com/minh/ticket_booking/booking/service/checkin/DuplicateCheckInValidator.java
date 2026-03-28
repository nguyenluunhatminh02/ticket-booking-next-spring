package com.minh.ticket_booking.booking.service.checkin;

import com.minh.ticket_booking.booking.entity.Ticket;
import com.minh.ticket_booking.booking.repository.CheckInRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Validates that a ticket hasn't already been successfully checked in.
 * Second in the chain — prevents duplicate check-ins.
 */
@Component
@Order(2)
@RequiredArgsConstructor
public class DuplicateCheckInValidator implements CheckInValidator {

    private final CheckInRepository checkInRepository;

    @Override
    public String validate(Ticket ticket) {
        if (checkInRepository.existsByTicketIdAndSuccessfulTrue(ticket.getId())) {
            return "Already checked in";
        }
        return null; // passes validation
    }
}
