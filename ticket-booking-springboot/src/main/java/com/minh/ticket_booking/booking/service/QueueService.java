package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.config.TicketProperties;
import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.response.QueuePositionResponse;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.QueueEntry;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.QueueStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.exception.QueueException;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.repository.QueueEntryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class QueueService {

    private final QueueEntryRepository queueEntryRepository;
    private final EventRepository eventRepository;
    private final TicketProperties ticketProperties;
    private final SimpMessagingTemplate messagingTemplate;
    private final RedisQueueService redisQueueService;

    // === JOIN QUEUE ===

    @Transactional
    public QueuePositionResponse joinQueue(UUID eventId, User user) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        if (event.getStatus() != EventStatus.ON_SALE && event.getStatus() != EventStatus.PRESALE) {
            throw new BookingException("Event is not currently on sale", HttpStatus.BAD_REQUEST);
        }

        if (!Boolean.TRUE.equals(event.getQueueEnabled())) {
            throw new BookingException("Queue is not enabled for this event", HttpStatus.BAD_REQUEST);
        }

        // Rate limiting: max 5 queue join attempts per user per event per 60 seconds (anti-bot)
        if (!redisQueueService.isAllowed(user.getId(), eventId, 5, 60)) {
            throw new BookingException("Too many requests. Please wait before trying again.", HttpStatus.TOO_MANY_REQUESTS);
        }

        // Check if already in queue
        Optional<QueueEntry> existingOpt = queueEntryRepository.findByUserIdAndEventId(user.getId(), eventId);
        if (existingOpt.isPresent()) {
            QueueEntry existing = existingOpt.get();
            if (existing.getStatus() == QueueStatus.WAITING || existing.getStatus() == QueueStatus.ACTIVE) {
                throw QueueException.alreadyInQueue();
            }
            // Delete old expired/completed entry so new one can be created (unique constraint)
            queueEntryRepository.delete(existing);
            queueEntryRepository.flush();
        }

        // Calculate position (also stored atomically in Redis for fast reads)
        long redisPos = redisQueueService.atomicJoinQueue(eventId, user.getId());

        QueueEntry entry = QueueEntry.builder()
                .user(user)
                .event(event)
                .queueToken(UUID.randomUUID().toString())
                .position((int) redisPos)
                .status(QueueStatus.WAITING)
                .joinedAt(Instant.now())
                .build();

        // Auto-activate if under threshold
        if (redisPos <= ticketProperties.getQueue().getActivationThreshold()) {
            entry.setStatus(QueueStatus.ACTIVE);
            entry.setActivatedAt(Instant.now());
            entry.setExpiresAt(Instant.now().plus(
                    ticketProperties.getQueue().getActiveSlotDurationSeconds(), ChronoUnit.SECONDS));
        }

        entry = queueEntryRepository.save(entry);
        log.info("User {} joined queue for event {}. Position: {}", user.getId(), eventId, entry.getPosition());

        return BookingMapper.toQueuePositionResponse(entry, totalInQueue + 1);
    }

    // === CHECK QUEUE POSITION ===

    @Transactional(readOnly = true)
    public QueuePositionResponse getQueuePosition(String queueToken) {
        QueueEntry entry = queueEntryRepository.findByQueueToken(queueToken)
                .orElseThrow(() -> new ResourceNotFoundException("QueueEntry", "token", queueToken));

        int totalInQueue = (int) queueEntryRepository.countByEventIdAndStatusIn(
                entry.getEvent().getId(), List.of(QueueStatus.WAITING, QueueStatus.ACTIVE));

        return BookingMapper.toQueuePositionResponse(entry, totalInQueue);
    }

    // === LEAVE QUEUE ===

    @Transactional
    public void leaveQueue(String queueToken, UUID userId) {
        QueueEntry entry = queueEntryRepository.findByQueueToken(queueToken)
                .orElseThrow(() -> new ResourceNotFoundException("QueueEntry", "token", queueToken));

        if (!entry.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized", HttpStatus.FORBIDDEN);
        }

        entry.setStatus(QueueStatus.EXPIRED);
        entry.setCompletedAt(Instant.now());
        queueEntryRepository.save(entry);

        // Remove from Redis queue
        redisQueueService.removeFromQueue(entry.getEvent().getId(), userId);

        log.info("User {} left queue for event {}", userId, entry.getEvent().getId());
    }

    // === SCHEDULED: Process queue batch ===

    @Scheduled(fixedDelayString = "${ticket.queue.process-interval-ms:5000}")
    @Transactional
    public void processQueueBatch() {
        // Get all events with active queues
        List<Event> events = eventRepository.findByStatusIn(List.of(EventStatus.ON_SALE, EventStatus.PRESALE));

        for (Event event : events) {
            if (!Boolean.TRUE.equals(event.getQueueEnabled())) continue;

            // Expire old active entries
            queueEntryRepository.expireActiveEntries(Instant.now());

            // Count current active
            long activeCount = queueEntryRepository.countByEventIdAndStatusIn(
                    event.getId(), List.of(QueueStatus.ACTIVE));

            // Activate more if needed
            int slotsToFill = ticketProperties.getQueue().getBatchSize() - (int) activeCount;
            if (slotsToFill > 0) {
                List<QueueEntry> waitingEntries = queueEntryRepository
                        .findByEventIdAndStatusOrderByPosition(event.getId(), QueueStatus.WAITING);

                int activated = 0;
                for (QueueEntry entry : waitingEntries) {
                    if (activated >= slotsToFill) break;

                    entry.setStatus(QueueStatus.ACTIVE);
                    entry.setActivatedAt(Instant.now());
                    entry.setExpiresAt(Instant.now().plus(
                            ticketProperties.getQueue().getActiveSlotDurationSeconds(), ChronoUnit.SECONDS));
                    queueEntryRepository.save(entry);
                    activated++;

                    // Notify user via WebSocket
                    try {
                        messagingTemplate.convertAndSend(
                                "/topic/queue/" + entry.getQueueToken(),
                                BookingMapper.toQueuePositionResponse(entry,
                                        (int) queueEntryRepository.countByEventIdAndStatusIn(
                                                event.getId(), List.of(QueueStatus.WAITING, QueueStatus.ACTIVE))));
                    } catch (Exception e) {
                        log.warn("Failed to notify queue entry {}: {}", entry.getId(), e.getMessage());
                    }
                }

                if (activated > 0) {
                    log.info("Activated {} queue entries for event {}", activated, event.getId());
                }
            }
        }
    }
}
