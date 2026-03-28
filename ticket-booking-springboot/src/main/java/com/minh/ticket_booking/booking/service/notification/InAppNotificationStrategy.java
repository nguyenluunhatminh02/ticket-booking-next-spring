package com.minh.ticket_booking.booking.service.notification;

import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.Ticket;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * In-App notification strategy — pushes real-time updates via WebSocket.
 */
@Slf4j
@Component
public class InAppNotificationStrategy implements NotificationStrategy {

    private final SimpMessagingTemplate messagingTemplate;

    public InAppNotificationStrategy(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    public String getChannel() {
        return "IN_APP";
    }

    @Override
    public boolean isAvailable() {
        return messagingTemplate != null;
    }

    @Override
    public void sendBookingConfirmation(Reservation reservation) {
        try {
            messagingTemplate.convertAndSendToUser(
                    reservation.getUser().getId().toString(),
                    "/queue/notifications",
                    Map.of(
                            "type", "BOOKING_CONFIRMED",
                            "eventName", reservation.getEvent().getName(),
                            "reservationId", reservation.getId().toString(),
                            "ticketCount", reservation.getTicketCount()
                    )
            );
            log.info("In-app booking confirmation sent to user {}", reservation.getUser().getId());
        } catch (Exception e) {
            log.error("Failed to send in-app booking notification: {}", e.getMessage());
        }
    }

    @Override
    public void sendTicketIssued(Ticket ticket) {
        try {
            messagingTemplate.convertAndSendToUser(
                    ticket.getUser().getId().toString(),
                    "/queue/notifications",
                    Map.of(
                            "type", "TICKET_ISSUED",
                            "ticketCode", ticket.getTicketCode(),
                            "eventName", ticket.getEvent().getName(),
                            "tierName", ticket.getTierName()
                    )
            );
            log.info("In-app ticket notification sent to user {}", ticket.getUser().getId());
        } catch (Exception e) {
            log.error("Failed to send in-app ticket notification: {}", e.getMessage());
        }
    }

    @Override
    public void sendSagaUpdate(BookingSaga saga) {
        try {
            messagingTemplate.convertAndSendToUser(
                    saga.getUserId().toString(),
                    "/queue/notifications",
                    Map.of(
                            "type", "SAGA_UPDATE",
                            "sagaId", saga.getId().toString(),
                            "status", saga.getStatus().name(),
                            "currentStep", saga.getCurrentStep() != null ? saga.getCurrentStep() : "N/A"
                    )
            );
            log.info("In-app saga update sent for saga {}", saga.getId());
        } catch (Exception e) {
            log.error("Failed to send in-app saga notification: {}", e.getMessage());
        }
    }
}
