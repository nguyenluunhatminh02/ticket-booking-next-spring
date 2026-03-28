package com.minh.ticket_booking.booking.service.saga;

import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.event.EventProducer;
import com.minh.ticket_booking.booking.event.KafkaEvents;
import com.minh.ticket_booking.booking.repository.ReservationRepository;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import com.minh.ticket_booking.booking.service.TicketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Saga Step 3: Issue Tickets
 *
 * Execute: Generates tickets with QR codes for the confirmed reservation.
 * Compensate: Cancels all issued tickets.
 */
@Slf4j
@Component
@Order(3)
@RequiredArgsConstructor
public class IssueTicketsStepHandler implements SagaStepHandler {

    public static final String STEP_NAME = "ISSUE_TICKETS";

    private final TicketService ticketService;
    private final TicketRepository ticketRepository;
    private final ReservationRepository reservationRepository;
    private final EventProducer eventProducer;

    @Override
    public String getStepName() {
        return STEP_NAME;
    }

    @Override
    public void execute(BookingSaga saga, SagaStep step) {
        if (saga.getReservationId() == null) {
            throw new RuntimeException("No reservation ID — cannot issue tickets");
        }

        Reservation reservation = reservationRepository.findByIdWithDetails(saga.getReservationId())
                .orElseThrow(() -> new RuntimeException("Reservation not found: " + saga.getReservationId()));

        List<Ticket> tickets = ticketService.issueTicketsForReservation(reservation);

        if (tickets.isEmpty()) {
            throw new RuntimeException("No tickets were issued — reservation may have no items");
        }

        // Publish Kafka events for each ticket
        for (Ticket ticket : tickets) {
            eventProducer.publishTicketBooked(KafkaEvents.TicketBookedEvent.builder()
                    .ticketId(ticket.getId())
                    .ticketCode(ticket.getTicketCode())
                    .eventId(saga.getEventId())
                    .eventName(reservation.getEvent().getName())
                    .userId(saga.getUserId())
                    .userEmail(reservation.getUser().getEmail())
                    .tierName(ticket.getTierName())
                    .seatLabel(ticket.getSeatLabel())
                    .price(ticket.getPrice())
                    .currency(ticket.getCurrency())
                    .build());
        }

        step.setResponse("Issued " + tickets.size() + " tickets: "
                + tickets.stream().map(Ticket::getTicketCode).toList());

        log.info("Saga {} — Step ISSUE_TICKETS completed: {} tickets issued", saga.getId(), tickets.size());
    }

    @Override
    public void compensate(BookingSaga saga, SagaStep step) {
        if (saga.getReservationId() == null) {
            log.info("Saga {} — No tickets to compensate", saga.getId());
            return;
        }

        try {
            List<Ticket> tickets = ticketRepository.findByReservationId(saga.getReservationId());
            int cancelled = 0;
            for (Ticket ticket : tickets) {
                if (ticket.getStatus() == TicketStatus.VALID) {
                    ticket.setStatus(TicketStatus.CANCELLED);
                    ticketRepository.save(ticket);
                    cancelled++;
                }
            }
            log.info("Saga {} — COMPENSATED: {} tickets cancelled", saga.getId(), cancelled);
        } catch (Exception e) {
            log.error("Saga {} — Compensation failed for tickets: {}", saga.getId(), e.getMessage());
            throw new RuntimeException("Ticket compensation failed: " + e.getMessage(), e);
        }
    }
}
