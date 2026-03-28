package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.config.TicketProperties;
import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.request.ReserveTicketsRequest;
import com.minh.ticket_booking.booking.dto.response.ReservationResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.QueueStatus;
import com.minh.ticket_booking.booking.entity.enums.ReservationItemStatus;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.entity.enums.SeatStatus;
import com.minh.ticket_booking.booking.exception.*;
import com.minh.ticket_booking.booking.repository.*;
import com.minh.ticket_booking.booking.event.EventProducer;
import com.minh.ticket_booking.booking.event.KafkaEvents;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final EventRepository eventRepository;
    private final TicketTierRepository ticketTierRepository;
    private final SeatRepository seatRepository;
    private final TicketProperties ticketProperties;
    private final RedissonClient redissonClient;
    private final SimpMessagingTemplate messagingTemplate;
    private final QueueEntryRepository queueEntryRepository;
    private final EventProducer eventProducer;

    // === RESERVE TICKETS (3-layer anti-oversell) ===

    @Transactional
    public ReservationResponse reserveTickets(ReserveTicketsRequest request, User user) {
        UUID eventId = request.getEventId();
        UUID tierId = request.getTierId();
        int quantity = request.getQuantity();

        // Validate limits
        if (quantity > ticketProperties.getReservation().getMaxSeatsPerRequest()) {
            throw new BookingException(
                    "Cannot reserve more than " + ticketProperties.getReservation().getMaxSeatsPerRequest() + " seats per request",
                    HttpStatus.BAD_REQUEST);
        }

        // Layer 1: Distributed lock
        String lockKey = "lock:reservation:" + eventId + ":" + tierId;
        RLock lock = redissonClient.getLock(lockKey);

        try {
            boolean acquired = lock.tryLock(10, 30, TimeUnit.SECONDS);
            if (!acquired) {
                throw new BookingException("System is busy processing reservations. Please try again.", HttpStatus.SERVICE_UNAVAILABLE);
            }

            return executeReservation(request, user, eventId, tierId, quantity);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BookingException("Reservation interrupted", HttpStatus.SERVICE_UNAVAILABLE);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private ReservationResponse executeReservation(ReserveTicketsRequest request, User user,
                                                     UUID eventId, UUID tierId, int quantity) {
        // Validate event
        Event event = eventRepository.findByIdWithDetails(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        if (event.getStatus() != EventStatus.ON_SALE && event.getStatus() != EventStatus.PRESALE) {
            throw new BookingException("Event is not currently on sale", HttpStatus.BAD_REQUEST);
        }

        // Queue gating: if event has queue enabled, user must have an ACTIVE queue entry
        if (Boolean.TRUE.equals(event.getQueueEnabled())) {
            var queueEntry = queueEntryRepository.findByUserIdAndEventId(user.getId(), eventId);
            if (queueEntry.isEmpty() || queueEntry.get().getStatus() != QueueStatus.ACTIVE) {
                throw new BookingException(
                        "You must have an active queue position to reserve tickets for this event. Please join the queue first.",
                        HttpStatus.FORBIDDEN);
            }
        }

        // Validate tier
        TicketTier tier = ticketTierRepository.findById(tierId)
                .orElseThrow(() -> new ResourceNotFoundException("TicketTier", "id", tierId));

        // Check per-user limit
        long existingCount = reservationRepository.sumTicketCountByUserAndEvent(
                user.getId(), eventId, List.of(ReservationStatus.PENDING, ReservationStatus.CONFIRMED));

        int maxPerUser = Math.min(event.getMaxTicketsPerUser(), tier.getMaxPerUser());
        if (existingCount + quantity > maxPerUser) {
            throw new TicketLimitExceededException(maxPerUser, (int) existingCount);
        }

        // Layer 2: Pessimistic lock on seats
        List<Seat> seats;
        if (request.getSeatIds() != null && !request.getSeatIds().isEmpty()) {
            // Assigned seating
            seats = seatRepository.findAvailableSeatsForUpdate(eventId, request.getSeatIds());
            if (seats.size() != request.getSeatIds().size()) {
                throw SeatUnavailableException.noSeatsAvailable();
            }
        } else {
            // General admission - auto-select
            seats = seatRepository.findAvailableSeatsForUpdate(eventId, tierId, PageRequest.of(0, quantity));
            if (seats.size() < quantity) {
                throw SeatUnavailableException.noSeatsAvailable();
            }
        }

        // Layer 3: Optimistic lock on tier
        int updated = ticketTierRepository.decrementAvailableQuantity(tierId, quantity, tier.getVersion());
        if (updated == 0) {
            throw SeatUnavailableException.noSeatsAvailable();
        }

        // Also decrement event-level count
        int eventUpdated = eventRepository.decrementAvailableTickets(eventId, quantity);
        if (eventUpdated == 0) {
            throw SeatUnavailableException.noSeatsAvailable();
        }

        // Mark seats as reserved
        List<UUID> seatIds = seats.stream().map(Seat::getId).collect(Collectors.toList());
        seatRepository.updateSeatStatus(seatIds, SeatStatus.RESERVED);

        // Calculate total amount
        BigDecimal totalAmount = seats.stream()
                .map(Seat::getEffectivePrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Create reservation
        Reservation reservation = Reservation.builder()
                .user(user)
                .event(event)
                .status(ReservationStatus.PENDING)
                .totalAmount(totalAmount)
                .currency(tier.getCurrency())
                .ticketCount(quantity)
                .expiresAt(Instant.now().plus(ticketProperties.getReservation().getExpiryMinutes(), ChronoUnit.MINUTES))
                .build();

        reservation = reservationRepository.save(reservation);

        // Create reservation items
        for (Seat seat : seats) {
            ReservationItem item = ReservationItem.builder()
                    .seat(seat)
                    .tier(tier)
                    .priceAtBooking(seat.getEffectivePrice())
                    .status(ReservationItemStatus.RESERVED)
                    .build();
            reservation.addItem(item);
        }
        reservation = reservationRepository.save(reservation);

        log.info("Reservation created: {} for user {} - {} tickets for event {}",
                reservation.getId(), user.getId(), quantity, eventId);

        // Broadcast seat map update
        broadcastSeatUpdate(eventId);

        // Publish Kafka event
        eventProducer.publishReservationCreated(KafkaEvents.ReservationCreatedEvent.builder()
                .reservationId(reservation.getId())
                .eventId(eventId)
                .eventName(event.getName())
                .userId(user.getId())
                .userEmail(user.getEmail())
                .tierName(tier.getName())
                .quantity(quantity)
                .totalAmount(reservation.getTotalAmount())
                .currency(reservation.getCurrency())
                .expiresAt(reservation.getExpiresAt())
                .build());

        return BookingMapper.toReservationResponse(reservation);
    }

    // === GET RESERVATIONS ===

    @Transactional(readOnly = true)
    public List<ReservationResponse> getUserReservations(UUID userId) {
        return reservationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(BookingMapper::toReservationResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ReservationResponse getReservation(UUID reservationId, UUID userId) {
        Reservation reservation = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", "id", reservationId));

        if (!reservation.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized to view this reservation", HttpStatus.FORBIDDEN);
        }
        return BookingMapper.toReservationResponse(reservation);
    }

    // === CANCEL RESERVATION ===

    @Transactional
    public ReservationResponse cancelReservation(UUID reservationId, UUID userId) {
        Reservation reservation = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", "id", reservationId));

        if (!reservation.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized to cancel this reservation", HttpStatus.FORBIDDEN);
        }

        if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new BookingException("Only PENDING reservations can be cancelled", HttpStatus.BAD_REQUEST);
        }

        releaseReservation(reservation);

        log.info("Reservation cancelled: {} by user {}", reservationId, userId);
        return BookingMapper.toReservationResponse(reservation);
    }

    // === CONFIRM RESERVATION (called by PaymentService) ===

    @Transactional
    public void confirmReservation(UUID reservationId) {
        Reservation reservation = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", "id", reservationId));

        reservation.setStatus(ReservationStatus.CONFIRMED);
        reservation.setConfirmedAt(Instant.now());

        // Update seat status to SOLD
        List<UUID> seatIds = reservation.getItems().stream()
                .filter(item -> item.getSeat() != null)
                .map(item -> item.getSeat().getId())
                .collect(Collectors.toList());

        if (!seatIds.isEmpty()) {
            seatRepository.updateSeatStatus(seatIds, SeatStatus.SOLD);
        }

        // Update item statuses
        reservation.getItems().forEach(item -> item.setStatus(ReservationItemStatus.CONFIRMED));
        reservationRepository.save(reservation);

        // Auto-transition to SOLD_OUT if no tickets remain
        Event event = reservation.getEvent();
        if (event.getAvailableTickets() != null && event.getAvailableTickets() <= 0) {
            event.setStatus(EventStatus.SOLD_OUT);
            eventRepository.save(event);
            log.info("Event {} auto-transitioned to SOLD_OUT", event.getId());
        }

        log.info("Reservation confirmed: {}", reservationId);
        broadcastSeatUpdate(reservation.getEvent().getId());
    }

    // === RELEASE EXPIRED RESERVATION ===

    @Transactional
    public void releaseReservation(Reservation reservation) {
        reservation.setStatus(ReservationStatus.CANCELLED);
        reservation.setCancelledAt(Instant.now());

        // Release seats
        List<UUID> seatIds = reservation.getItems().stream()
                .filter(item -> item.getSeat() != null)
                .map(item -> item.getSeat().getId())
                .collect(Collectors.toList());

        if (!seatIds.isEmpty()) {
            seatRepository.updateSeatStatus(seatIds, SeatStatus.AVAILABLE);
        }

        // Restore tier and event counts
        reservation.getItems().stream()
                .collect(Collectors.groupingBy(item -> item.getTier().getId(), Collectors.counting()))
                .forEach((tierId, count) -> ticketTierRepository.incrementAvailableQuantity(tierId, count.intValue()));

        eventRepository.incrementAvailableTickets(reservation.getEvent().getId(), reservation.getTicketCount());

        // Auto-transition back from SOLD_OUT to ON_SALE if tickets become available
        Event event = eventRepository.findById(reservation.getEvent().getId()).orElse(null);
        if (event != null && event.getStatus() == EventStatus.SOLD_OUT && event.getAvailableTickets() > 0) {
            event.setStatus(EventStatus.ON_SALE);
            eventRepository.save(event);
            log.info("Event {} transitioned back to ON_SALE after releasing tickets", event.getId());
        }

        // Update item statuses
        reservation.getItems().forEach(item -> item.setStatus(ReservationItemStatus.CANCELLED));
        reservationRepository.save(reservation);

        broadcastSeatUpdate(reservation.getEvent().getId());
    }

    // === REACTIVATE EXPIRED/CANCELLED RESERVATION ===

    @Transactional
    public boolean reactivateReservation(Reservation reservation) {
        log.info("Attempting to reactivate reservation: {}", reservation.getId());

        UUID eventId = reservation.getEvent().getId();

        // Distributed lock to prevent race conditions (matching reserveTickets pattern)
        String lockKey = "lock:reservation:" + eventId + ":reactivate";
        RLock lock = redissonClient.getLock(lockKey);

        try {
            boolean acquired = lock.tryLock(10, 30, TimeUnit.SECONDS);
            if (!acquired) {
                log.warn("Cannot reactivate reservation {} — could not acquire lock", reservation.getId());
                return false;
            }

            return executeReactivation(reservation);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Reactivation interrupted for reservation {}", reservation.getId());
            return false;
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private boolean executeReactivation(Reservation reservation) {
        // Re-reserve seats (check they are still AVAILABLE)
        List<Seat> seats = reservation.getItems().stream()
                .filter(item -> item.getSeat() != null)
                .map(item -> item.getSeat())
                .collect(Collectors.toList());

        if (!seats.isEmpty()) {
            // Use pessimistic lock to refresh seat statuses from DB
            List<UUID> seatIds = seats.stream().map(Seat::getId).collect(Collectors.toList());
            List<Seat> freshSeats = seatRepository.findAllById(seatIds);

            // Check all seats are still AVAILABLE
            for (Seat seat : freshSeats) {
                if (seat.getStatus() != SeatStatus.AVAILABLE) {
                    log.warn("Cannot reactivate reservation {} — seat {} is {}", reservation.getId(), seat.getId(), seat.getStatus());
                    return false;
                }
            }

            // Re-reserve seats
            seatRepository.updateSeatStatus(seatIds, SeatStatus.RESERVED);
        }

        // Re-decrement tier counts using proper decrement (not negative increment)
        for (var entry : reservation.getItems().stream()
                .collect(Collectors.groupingBy(item -> item.getTier(), Collectors.counting()))
                .entrySet()) {
            UUID tierId = entry.getKey().getId();
            int count = entry.getValue().intValue();
            int updated = ticketTierRepository.decrementAvailableQuantity(tierId, count, entry.getKey().getVersion());
            if (updated == 0) {
                log.warn("Cannot reactivate reservation {} — tier {} has insufficient availability", reservation.getId(), tierId);
                // Rollback seat status
                if (!seats.isEmpty()) {
                    List<UUID> seatIds = seats.stream().map(Seat::getId).collect(Collectors.toList());
                    seatRepository.updateSeatStatus(seatIds, SeatStatus.AVAILABLE);
                }
                return false;
            }
        }

        // Re-decrement event count and check result
        int eventUpdated = eventRepository.decrementAvailableTickets(reservation.getEvent().getId(), reservation.getTicketCount());
        if (eventUpdated == 0) {
            log.warn("Cannot reactivate reservation {} — event has insufficient availability", reservation.getId());
            // Rollback tier counts
            reservation.getItems().stream()
                    .collect(Collectors.groupingBy(item -> item.getTier().getId(), Collectors.counting()))
                    .forEach((tierId, count) -> ticketTierRepository.incrementAvailableQuantity(tierId, count.intValue()));
            // Rollback seat status
            if (!seats.isEmpty()) {
                List<UUID> seatIds = seats.stream().map(Seat::getId).collect(Collectors.toList());
                seatRepository.updateSeatStatus(seatIds, SeatStatus.AVAILABLE);
            }
            return false;
        }

        // Reset reservation status
        reservation.setStatus(ReservationStatus.PENDING);
        reservation.setCancelledAt(null);
        reservation.setExpiresAt(Instant.now().plus(ticketProperties.getReservation().getExpiryMinutes(), ChronoUnit.MINUTES));
        reservation.getItems().forEach(item -> item.setStatus(ReservationItemStatus.PENDING));
        reservationRepository.save(reservation);

        log.info("Reservation reactivated: {}", reservation.getId());
        broadcastSeatUpdate(reservation.getEvent().getId());
        return true;
    }

    // === EXTEND RESERVATION EXPIRY ===

    @Transactional
    public void extendExpiry(Reservation reservation, int additionalMinutes) {
        Instant newExpiry = Instant.now().plus(additionalMinutes, ChronoUnit.MINUTES);
        if (newExpiry.isAfter(reservation.getExpiresAt())) {
            reservation.setExpiresAt(newExpiry);
            reservationRepository.save(reservation);
            log.debug("Extended reservation {} expiry to {}", reservation.getId(), newExpiry);
        }
    }

    // === WEBSOCKET BROADCAST ===

    private void broadcastSeatUpdate(UUID eventId) {
        try {
            if (ticketProperties.getSeat().isWebsocketUpdateEnabled()) {
                List<Seat> seats = seatRepository.findByEventId(eventId);
                Event event = eventRepository.findById(eventId).orElse(null);
                if (event != null) {
                    messagingTemplate.convertAndSend(
                            "/topic/events/" + eventId + "/seats",
                            BookingMapper.toSeatMapResponse(event, seats));
                }
            }
        } catch (Exception e) {
            log.warn("Failed to broadcast seat update for event {}: {}", eventId, e.getMessage());
        }
    }
}
