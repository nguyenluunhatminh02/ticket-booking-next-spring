package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.service.EmailService;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.Ticket;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.repository.CheckInRepository;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Handles post-event completion tasks:
 * - Automatically marks events as COMPLETED after they end
 * - Sends batch thank-you emails to all ticket holders
 * - Generates event summary statistics
 *
 * Runs via @Scheduled to check for completed events periodically.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EventCompletionService {

    private final EventRepository eventRepository;
    private final TicketRepository ticketRepository;
    private final CheckInRepository checkInRepository;
    private final EmailService emailService;

    /**
     * Check for events that have ended (event date + 6 hours in the past)
     * and mark them as COMPLETED, then send batch thank-you emails.
     * Runs every 30 minutes.
     */
    @Scheduled(fixedRate = 1800000) // 30 minutes
    @Transactional
    public void processCompletedEvents() {
        Instant cutoff = Instant.now().minus(6, ChronoUnit.HOURS);

        // Find ON_SALE or PRESALE events whose date has passed
        List<Event> endedEvents = eventRepository.findEventsEndedBefore(cutoff,
                List.of(EventStatus.ON_SALE, EventStatus.PRESALE, EventStatus.SOLD_OUT));

        if (endedEvents.isEmpty()) return;

        log.info("Found {} events to mark as COMPLETED", endedEvents.size());

        for (Event event : endedEvents) {
            try {
                completeEvent(event);
            } catch (Exception e) {
                log.error("Failed to complete event {}: {}", event.getId(), e.getMessage(), e);
            }
        }
    }

    /**
     * Mark an event as COMPLETED and send batch thank-you emails.
     */
    @Transactional
    public void completeEvent(Event event) {
        event.setStatus(EventStatus.COMPLETED);
        eventRepository.save(event);
        log.info("Event marked as COMPLETED: {} ({})", event.getName(), event.getId());

        // Send batch thank-you emails asynchronously
        sendBatchThankYouEmails(event);
    }

    /**
     * Send thank-you emails to all VALID ticket holders for an event.
     */
    public void sendBatchThankYouEmails(Event event) {
        List<Ticket> tickets = ticketRepository.findByEventIdAndStatus(event.getId(), TicketStatus.VALID);
        List<Ticket> usedTickets = ticketRepository.findByEventIdAndStatus(event.getId(), TicketStatus.USED);

        // Combine VALID and USED tickets — all legitimate attendees
        tickets.addAll(usedTickets);

        if (tickets.isEmpty()) {
            log.info("No ticket holders to thank for event: {}", event.getName());
            return;
        }

        // Deduplicate by user (a user may have multiple tickets)
        Map<String, List<Ticket>> ticketsByEmail = tickets.stream()
                .filter(t -> t.getUser() != null && t.getUser().getEmail() != null)
                .collect(Collectors.groupingBy(t -> t.getUser().getEmail()));

        long totalAttendees = ticketsByEmail.size();
        long totalCheckedIn = checkInRepository.countByEventIdAndSuccessfulTrue(event.getId());

        String eventDateStr = formatEventDate(event.getEventDate());

        log.info("Sending batch thank-you emails to {} attendees for event: {}", totalAttendees, event.getName());

        int sent = 0;
        for (var entry : ticketsByEmail.entrySet()) {
            try {
                User user = entry.getValue().getFirst().getUser();
                emailService.sendPostEventThanksEmail(
                        user.getEmail(),
                        user.getFirstName() != null ? user.getFirstName() : user.getEmail().split("@")[0],
                        Map.of(
                                "eventName", event.getName(),
                                "totalAttendees", String.valueOf(totalAttendees),
                                "totalCheckedIn", String.valueOf(totalCheckedIn),
                                "eventDate", eventDateStr
                        )
                );
                sent++;
            } catch (Exception e) {
                log.error("Failed to send thank-you email to {}: {}", entry.getKey(), e.getMessage());
            }
        }

        log.info("Sent {}/{} thank-you emails for event: {}", sent, totalAttendees, event.getName());
    }

    private String formatEventDate(Instant eventDate) {
        if (eventDate == null) return "N/A";
        return DateTimeFormatter.ofPattern("MMM dd, yyyy")
                .withZone(ZoneId.systemDefault())
                .format(eventDate);
    }
}
