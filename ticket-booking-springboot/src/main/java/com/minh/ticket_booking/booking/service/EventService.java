package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.config.TicketProperties;
import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.request.CreateEventRequest;
import com.minh.ticket_booking.booking.dto.request.CreateTicketTierRequest;
import com.minh.ticket_booking.booking.dto.response.EventResponse;
import com.minh.ticket_booking.booking.dto.response.SeatMapResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.SeatStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.repository.*;
import com.minh.ticket_booking.booking.specification.EventSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.minh.ticket_booking.booking.specification.EventSpecification.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class EventService {

    private final EventRepository eventRepository;
    private final VenueRepository venueRepository;
    private final TicketTierRepository ticketTierRepository;
    private final SeatRepository seatRepository;
    private final TicketProperties ticketProperties;

    // === PUBLIC QUERIES ===

    @Transactional(readOnly = true)
    public Page<EventResponse> listEvents(List<EventStatus> statuses, EventCategory category,
                                           String city, Instant fromDate, Instant toDate, Pageable pageable) {
        if (statuses == null || statuses.isEmpty()) {
            statuses = List.of(EventStatus.ON_SALE, EventStatus.PRESALE);
        }
        // Specification pattern: composable, null-safe filters — easy to extend
        org.springframework.data.jpa.domain.Specification<Event> spec =
                org.springframework.data.jpa.domain.Specification.where(hasStatusIn(statuses))
                        .and(hasCategory(category))
                        .and(inCity(city))
                        .and(afterDate(fromDate))
                        .and(beforeDate(toDate));
        return eventRepository.findAll(spec, pageable)
                .map(BookingMapper::toEventResponse);
    }

    @Cacheable(value = "eventDetails", key = "#eventId")
    @Transactional(readOnly = true)
    public EventResponse getEvent(UUID eventId) {
        Event event = eventRepository.findByIdWithDetails(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));
        return BookingMapper.toEventResponse(event);
    }

    @Transactional(readOnly = true)
    public Page<EventResponse> searchEvents(String query, Pageable pageable) {
        return eventRepository.searchEvents(query, pageable)
                .map(BookingMapper::toEventResponse);
    }

    @Transactional(readOnly = true)
    public SeatMapResponse getSeatMap(UUID eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));
        List<Seat> seats = seatRepository.findByEventId(eventId);
        return BookingMapper.toSeatMapResponse(event, seats);
    }

    // === ADMIN OPERATIONS ===

    @Transactional
    public EventResponse createEvent(CreateEventRequest request, User creator) {
        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue", "id", request.getVenueId()));

        Event event = Event.builder()
                .venue(venue)
                .createdBy(creator)
                .name(request.getName())
                .description(request.getDescription())
                .artistName(request.getArtistName())
                .category(request.getCategory())
                .eventDate(request.getEventDate())
                .doorsOpenAt(request.getDoorsOpenAt())
                .coverImageUrl(request.getCoverImageUrl())
                .status(EventStatus.DRAFT)
                .totalTickets(0)
                .availableTickets(0)
                .maxTicketsPerUser(request.getMaxTicketsPerUser() != null
                        ? request.getMaxTicketsPerUser()
                        : ticketProperties.getReservation().getMaxTicketsPerUser())
                .queueEnabled(request.getQueueEnabled() != null ? request.getQueueEnabled() : false)
                .build();

        event = eventRepository.save(event);
        log.info("Event created: {} by user {}", event.getId(), creator.getId());
        return BookingMapper.toEventResponse(event);
    }

    @Transactional
    public EventResponse addTicketTier(UUID eventId, CreateTicketTierRequest request) {
        Event event = eventRepository.findByIdWithDetails(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        if (event.getStatus() != EventStatus.DRAFT) {
            throw new BookingException("Can only add tiers to DRAFT events", HttpStatus.BAD_REQUEST);
        }

        TicketTier tier = TicketTier.builder()
                .event(event)
                .name(request.getName())
                .description(request.getDescription())
                .price(request.getPrice())
                .currency(request.getCurrency() != null ? request.getCurrency() : "USD")
                .totalQuantity(request.getTotalQuantity())
                .availableQuantity(request.getTotalQuantity())
                .maxPerUser(request.getMaxPerUser() != null ? request.getMaxPerUser() : event.getMaxTicketsPerUser())
                .sortOrder(request.getSortOrder() != null ? request.getSortOrder() : event.getTicketTiers().size() + 1)
                .build();

        ticketTierRepository.save(tier);

        // Update event totals
        event.setTotalTickets(event.getTotalTickets() + request.getTotalQuantity());
        event.setAvailableTickets(event.getAvailableTickets() + request.getTotalQuantity());
        eventRepository.save(event);

        // Generate seats for this tier
        generateSeatsForTier(event, tier);

        log.info("Tier '{}' added to event {}: {} tickets", tier.getName(), eventId, request.getTotalQuantity());
        return getEvent(eventId);
    }

    @Transactional
    public EventResponse publishEvent(UUID eventId) {
        Event event = eventRepository.findByIdWithDetails(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        if (event.getStatus() != EventStatus.DRAFT) {
            throw new BookingException("Only DRAFT events can be published", HttpStatus.BAD_REQUEST);
        }
        if (event.getTicketTiers().isEmpty()) {
            throw new BookingException("Event must have at least one ticket tier", HttpStatus.BAD_REQUEST);
        }

        event.setStatus(EventStatus.ON_SALE);
        event.setOnSaleAt(Instant.now());
        eventRepository.save(event);

        log.info("Event published: {}", eventId);
        return BookingMapper.toEventResponse(event);
    }

    @Transactional
    public EventResponse cancelEvent(UUID eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        event.setStatus(EventStatus.CANCELLED);
        eventRepository.save(event);

        log.info("Event cancelled: {}", eventId);
        return BookingMapper.toEventResponse(event);
    }

    @Transactional
    @CacheEvict(value = "eventDetails", key = "#eventId")
    public EventResponse updateEvent(UUID eventId, CreateEventRequest request) {
        Event event = eventRepository.findByIdWithDetails(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        if (event.getStatus() != EventStatus.DRAFT) {
            throw new BookingException("Only DRAFT events can be edited", HttpStatus.BAD_REQUEST);
        }

        if (request.getVenueId() != null) {
            Venue venue = venueRepository.findById(request.getVenueId())
                    .orElseThrow(() -> new ResourceNotFoundException("Venue", "id", request.getVenueId()));
            event.setVenue(venue);
        }
        if (request.getName() != null) event.setName(request.getName());
        if (request.getDescription() != null) event.setDescription(request.getDescription());
        if (request.getArtistName() != null) event.setArtistName(request.getArtistName());
        if (request.getCategory() != null) event.setCategory(request.getCategory());
        if (request.getEventDate() != null) event.setEventDate(request.getEventDate());
        if (request.getDoorsOpenAt() != null) event.setDoorsOpenAt(request.getDoorsOpenAt());
        if (request.getCoverImageUrl() != null) event.setCoverImageUrl(request.getCoverImageUrl());
        if (request.getMaxTicketsPerUser() != null) event.setMaxTicketsPerUser(request.getMaxTicketsPerUser());
        if (request.getQueueEnabled() != null) event.setQueueEnabled(request.getQueueEnabled());

        eventRepository.save(event);
        log.info("Event updated: {}", eventId);
        return BookingMapper.toEventResponse(event);
    }

    // === INTERNAL HELPERS ===

    private void generateSeatsForTier(Event event, TicketTier tier) {
        List<Seat> seats = new ArrayList<>();
        int seatsPerRow = 20;
        int totalSeats = tier.getTotalQuantity();
        int seatNum = 1;
        int rowNum = 1;

        for (int i = 0; i < totalSeats; i++) {
            if (seatNum > seatsPerRow) {
                seatNum = 1;
                rowNum++;
            }
            String rowLetter = String.valueOf((char) ('A' + (rowNum - 1) % 26));

            Seat seat = Seat.builder()
                    .venue(event.getVenue())
                    .event(event)
                    .tier(tier)
                    .section(tier.getName())
                    .rowName(rowLetter)
                    .seatNumber(seatNum)
                    .status(SeatStatus.AVAILABLE)
                    .build();
            seats.add(seat);
            seatNum++;
        }

        seatRepository.saveAll(seats);
        log.debug("Generated {} seats for tier '{}' in event {}", totalSeats, tier.getName(), event.getId());
    }

    // Internal - used by ReservationService
    public Event getEventEntity(UUID eventId) {
        return eventRepository.findByIdWithDetails(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));
    }
}
