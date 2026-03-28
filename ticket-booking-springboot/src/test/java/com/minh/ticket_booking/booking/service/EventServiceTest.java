package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.config.TicketProperties;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock private EventRepository eventRepository;
    @Mock private VenueRepository venueRepository;
    @Mock private TicketTierRepository ticketTierRepository;
    @Mock private SeatRepository seatRepository;
    @Mock private TicketProperties ticketProperties;

    @InjectMocks private EventService eventService;

    private Venue testVenue;
    private Event testEvent;
    private User testUser;

    @BeforeEach
    void setUp() {
        testVenue = Venue.builder()
                .id(UUID.randomUUID())
                .name("Test Venue")
                .city("Ho Chi Minh")
                .country("VN")
                .capacity(1000)
                .build();

        testUser = new User();
        testUser.setId(UUID.randomUUID());
        testUser.setEmail("admin@test.com");

        testEvent = Event.builder()
                .id(UUID.randomUUID())
                .venue(testVenue)
                .createdBy(testUser)
                .name("Test Concert")
                .description("A great concert")
                .category(EventCategory.CONCERT)
                .status(EventStatus.ON_SALE)
                .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                .totalTickets(100)
                .availableTickets(100)
                .maxTicketsPerUser(4)
                .queueEnabled(false)
                .ticketTiers(new ArrayList<>())
                .seats(new ArrayList<>())
                .build();
    }

    @Nested
    @DisplayName("List Events")
    class ListEvents {
        @Test
        void shouldListEventsWithDefaultStatuses() {
            Page<Event> page = new PageImpl<>(List.of(testEvent));
            when(eventRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(page);

            Page<EventResponse> result = eventService.listEvents(null, null, null, null, null, Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().getFirst().getName()).isEqualTo("Test Concert");
        }

        @Test
        void shouldListEventsWithCustomStatuses() {
            Page<Event> page = new PageImpl<>(List.of(testEvent));
            List<EventStatus> statuses = List.of(EventStatus.DRAFT);
            when(eventRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(page);

            Page<EventResponse> result = eventService.listEvents(statuses, null, null, null, null, Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        void shouldListEventsWithCategoryFilter() {
            Page<Event> page = new PageImpl<>(List.of(testEvent));
            when(eventRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(page);

            Page<EventResponse> result = eventService.listEvents(null, EventCategory.CONCERT, null, null, null, Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        void shouldListEventsWithCityFilter() {
            Page<Event> page = new PageImpl<>(List.of(testEvent));
            when(eventRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(page);

            Page<EventResponse> result = eventService.listEvents(null, null, "Ho Chi Minh", null, null, Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Get Event")
    class GetEvent {
        @Test
        void shouldReturnEventById() {
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));

            EventResponse result = eventService.getEvent(testEvent.getId());

            assertThat(result.getName()).isEqualTo("Test Concert");
            assertThat(result.getVenue().getName()).isEqualTo("Test Venue");
        }

        @Test
        void shouldThrowWhenEventNotFound() {
            UUID id = UUID.randomUUID();
            when(eventRepository.findByIdWithDetails(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> eventService.getEvent(id))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Search Events")
    class SearchEvents {
        @Test
        void shouldSearchEventsByQuery() {
            Page<Event> page = new PageImpl<>(List.of(testEvent));
            when(eventRepository.searchEvents(eq("concert"), any(Pageable.class))).thenReturn(page);

            Page<EventResponse> result = eventService.searchEvents("concert", Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Get Seat Map")
    class GetSeatMap {
        @Test
        void shouldReturnSeatMap() {
            Seat seat = Seat.builder()
                    .id(UUID.randomUUID())
                    .section("VIP")
                    .rowName("A")
                    .seatNumber(1)
                    .status(SeatStatus.AVAILABLE)
                    .build();

            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));
            when(seatRepository.findByEventId(testEvent.getId())).thenReturn(List.of(seat));

            SeatMapResponse result = eventService.getSeatMap(testEvent.getId());

            assertThat(result.getEventName()).isEqualTo("Test Concert");
            assertThat(result.getTotalSeats()).isEqualTo(1);
            assertThat(result.getAvailableSeats()).isEqualTo(1);
            assertThat(result.getSections()).containsKey("VIP");
        }
    }

    @Nested
    @DisplayName("Create Event")
    class CreateEvent {
        @Test
        void shouldCreateEvent() {
            TicketProperties.ReservationConfig resConfig = new TicketProperties.ReservationConfig();
            resConfig.setMaxTicketsPerUser(4);
            when(ticketProperties.getReservation()).thenReturn(resConfig);
            when(venueRepository.findById(testVenue.getId())).thenReturn(Optional.of(testVenue));
            when(eventRepository.save(any(Event.class))).thenAnswer(inv -> {
                Event e = inv.getArgument(0);
                e.setId(UUID.randomUUID());
                return e;
            });

            CreateEventRequest request = CreateEventRequest.builder()
                    .venueId(testVenue.getId())
                    .name("New Event")
                    .category(EventCategory.CONCERT)
                    .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                    .build();

            EventResponse result = eventService.createEvent(request, testUser);

            assertThat(result.getName()).isEqualTo("New Event");
            assertThat(result.getStatus()).isEqualTo(EventStatus.DRAFT);
            verify(eventRepository).save(any(Event.class));
        }

        @Test
        void shouldThrowWhenVenueNotFound() {
            UUID venueId = UUID.randomUUID();
            when(venueRepository.findById(venueId)).thenReturn(Optional.empty());

            CreateEventRequest request = CreateEventRequest.builder()
                    .venueId(venueId)
                    .name("New Event")
                    .category(EventCategory.CONCERT)
                    .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                    .build();

            assertThatThrownBy(() -> eventService.createEvent(request, testUser))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Add Ticket Tier")
    class AddTicketTier {
        @Test
        void shouldAddTierToDraftEvent() {
            testEvent.setStatus(EventStatus.DRAFT);
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(ticketTierRepository.save(any(TicketTier.class))).thenAnswer(inv -> {
                TicketTier t = inv.getArgument(0);
                t.setId(UUID.randomUUID());
                return t;
            });
            when(eventRepository.save(any(Event.class))).thenReturn(testEvent);
            when(seatRepository.saveAll(anyList())).thenReturn(Collections.emptyList());

            CreateTicketTierRequest request = CreateTicketTierRequest.builder()
                    .name("VIP")
                    .price(new BigDecimal("99.99"))
                    .totalQuantity(50)
                    .build();

            EventResponse result = eventService.addTicketTier(testEvent.getId(), request);

            assertThat(result).isNotNull();
            verify(ticketTierRepository).save(any(TicketTier.class));
            verify(seatRepository).saveAll(anyList());
        }

        @Test
        void shouldRejectTierForNonDraftEvent() {
            testEvent.setStatus(EventStatus.ON_SALE);
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));

            CreateTicketTierRequest request = CreateTicketTierRequest.builder()
                    .name("VIP")
                    .price(new BigDecimal("99.99"))
                    .totalQuantity(50)
                    .build();

            assertThatThrownBy(() -> eventService.addTicketTier(testEvent.getId(), request))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("DRAFT");
        }
    }

    @Nested
    @DisplayName("Publish Event")
    class PublishEvent {
        @Test
        void shouldPublishDraftEvent() {
            testEvent.setStatus(EventStatus.DRAFT);
            TicketTier tier = TicketTier.builder().id(UUID.randomUUID()).name("GA").build();
            testEvent.getTicketTiers().add(tier);
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(eventRepository.save(any(Event.class))).thenReturn(testEvent);

            EventResponse result = eventService.publishEvent(testEvent.getId());

            assertThat(result).isNotNull();
            verify(eventRepository).save(argThat(e -> e.getStatus() == EventStatus.ON_SALE));
        }

        @Test
        void shouldRejectPublishWithoutTiers() {
            testEvent.setStatus(EventStatus.DRAFT);
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));

            assertThatThrownBy(() -> eventService.publishEvent(testEvent.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("at least one ticket tier");
        }

        @Test
        void shouldRejectPublishNonDraft() {
            testEvent.setStatus(EventStatus.ON_SALE);
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));

            assertThatThrownBy(() -> eventService.publishEvent(testEvent.getId()))
                    .isInstanceOf(BookingException.class);
        }
    }

    @Nested
    @DisplayName("Cancel Event")
    class CancelEvent {
        @Test
        void shouldCancelEvent() {
            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));
            when(eventRepository.save(any(Event.class))).thenReturn(testEvent);

            EventResponse result = eventService.cancelEvent(testEvent.getId());

            assertThat(result).isNotNull();
            verify(eventRepository).save(argThat(e -> e.getStatus() == EventStatus.CANCELLED));
        }
    }

    @Nested
    @DisplayName("Update Event")
    class UpdateEvent {
        @Test
        void shouldUpdateDraftEvent() {
            testEvent.setStatus(EventStatus.DRAFT);
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(eventRepository.save(any(Event.class))).thenReturn(testEvent);

            CreateEventRequest request = CreateEventRequest.builder()
                    .name("Updated Concert")
                    .description("Updated description")
                    .category(EventCategory.SPORTS)
                    .build();

            EventResponse result = eventService.updateEvent(testEvent.getId(), request);

            assertThat(result).isNotNull();
            assertThat(testEvent.getName()).isEqualTo("Updated Concert");
            assertThat(testEvent.getDescription()).isEqualTo("Updated description");
            assertThat(testEvent.getCategory()).isEqualTo(EventCategory.SPORTS);
            verify(eventRepository).save(testEvent);
        }

        @Test
        void shouldRejectUpdateForNonDraftEvent() {
            testEvent.setStatus(EventStatus.ON_SALE);
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));

            CreateEventRequest request = CreateEventRequest.builder()
                    .name("Updated Concert")
                    .build();

            assertThatThrownBy(() -> eventService.updateEvent(testEvent.getId(), request))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("DRAFT");
        }

        @Test
        void shouldUpdateVenueWhenProvided() {
            testEvent.setStatus(EventStatus.DRAFT);
            Venue newVenue = Venue.builder().id(UUID.randomUUID()).name("New Venue").build();

            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(venueRepository.findById(newVenue.getId())).thenReturn(Optional.of(newVenue));
            when(eventRepository.save(any(Event.class))).thenReturn(testEvent);

            CreateEventRequest request = CreateEventRequest.builder()
                    .venueId(newVenue.getId())
                    .build();

            eventService.updateEvent(testEvent.getId(), request);

            assertThat(testEvent.getVenue()).isEqualTo(newVenue);
        }
    }
}
