package com.minh.ticket_booking.booking.service.notification;

import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.Ticket;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Notification Dispatcher — selects and invokes the appropriate notification strategy.
 *
 * Design Pattern: Strategy (runtime channel selection)
 *
 * Supports multi-channel dispatch: send via ALL available channels or a specific one.
 */
@Slf4j
@Service
public class NotificationDispatcher {

    private final Map<String, NotificationStrategy> strategies;

    public NotificationDispatcher(List<NotificationStrategy> strategyList) {
        this.strategies = strategyList.stream()
                .collect(Collectors.toMap(NotificationStrategy::getChannel, Function.identity()));
        log.info("NotificationDispatcher initialized with channels: {}", strategies.keySet());
    }

    /** Send booking confirmation via all available channels */
    public void dispatchBookingConfirmation(Reservation reservation) {
        strategies.values().stream()
                .filter(NotificationStrategy::isAvailable)
                .forEach(s -> s.sendBookingConfirmation(reservation));
    }

    /** Send ticket issued via all available channels */
    public void dispatchTicketIssued(Ticket ticket) {
        strategies.values().stream()
                .filter(NotificationStrategy::isAvailable)
                .forEach(s -> s.sendTicketIssued(ticket));
    }

    /** Send saga update via all available channels */
    public void dispatchSagaUpdate(BookingSaga saga) {
        strategies.values().stream()
                .filter(NotificationStrategy::isAvailable)
                .forEach(s -> s.sendSagaUpdate(saga));
    }

    /** Send via a specific channel */
    public void sendViaChannel(String channel, Reservation reservation) {
        NotificationStrategy strategy = strategies.get(channel);
        if (strategy != null && strategy.isAvailable()) {
            strategy.sendBookingConfirmation(reservation);
        } else {
            log.warn("Notification channel {} is not available", channel);
        }
    }

    /** Get list of available channels */
    public List<String> getAvailableChannels() {
        return strategies.values().stream()
                .filter(NotificationStrategy::isAvailable)
                .map(NotificationStrategy::getChannel)
                .collect(Collectors.toList());
    }
}
