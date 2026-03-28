package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.config.TicketProperties;
import com.minh.ticket_booking.booking.dto.request.ReserveTicketsRequest;
import com.minh.ticket_booking.booking.dto.response.ReservationResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.*;
import com.minh.ticket_booking.booking.event.EventProducer;
import com.minh.ticket_booking.booking.exception.*;
import com.minh.ticket_booking.booking.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    @Mock private ReservationRepository reservationRepository;
    @Mock private EventRepository eventRepository;
    @Mock private TicketTierRepository ticketTierRepository;
    @Mock private SeatRepository seatRepository;
    @Mock private TicketProperties ticketProperties;
    @Mock private RedissonClient redissonClient;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private QueueEntryRepository queueEntryRepository;
    @Mock private EventProducer eventProducer;

    @InjectMocks private ReservationService reservationService;

    private User testUser;
    private Event testEvent;
    private TicketTier testTier;
    private Venue testVenue;
    private RLock mockLock;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(UUID.randomUUID());

        testVenue = Venue.builder()
                .id(UUID.randomUUID())
                .name("Test Venue")
                .city("HCMC")
                .country("VN")
                .capacity(500)
                .build();

        testEvent = Event.builder()
                .id(UUID.randomUUID())
                .venue(testVenue)
                .name("Test Event")
                .status(EventStatus.ON_SALE)
                .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                .totalTickets(100)
                .availableTickets(100)
                .maxTicketsPerUser(4)
                .queueEnabled(false)
                .ticketTiers(new ArrayList<>())
                .seats(new ArrayList<>())
                .build();

        testTier = TicketTier.builder()
                .id(UUID.randomUUID())
                .event(testEvent)
                .name("General Admission")
                .price(new BigDecimal("50.00"))
                .currency("USD")
                .totalQuantity(100)
                .availableQuantity(100)
                .maxPerUser(4)
                .version(0L)
                .build();

        mockLock = mock(RLock.class);
    }

    private void setupLockAndConfig() throws InterruptedException {
        TicketProperties.ReservationConfig resConfig = new TicketProperties.ReservationConfig();
        resConfig.setMaxSeatsPerRequest(10);
        resConfig.setExpiryMinutes(15);
        when(ticketProperties.getReservation()).thenReturn(resConfig);

        TicketProperties.SeatConfig seatConfig = new TicketProperties.SeatConfig();
        seatConfig.setWebsocketUpdateEnabled(false);
        lenient().when(ticketProperties.getSeat()).thenReturn(seatConfig);

        when(redissonClient.getLock(anyString())).thenReturn(mockLock);
        when(mockLock.tryLock(anyLong(), anyLong(), any())).thenReturn(true);
        when(mockLock.isHeldByCurrentThread()).thenReturn(true);
    }

    private List<Seat> createTestSeats(int count) {
        List<Seat> seats = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            seats.add(Seat.builder()
                    .id(UUID.randomUUID())
                    .event(testEvent)
                    .venue(testVenue)
                    .tier(testTier)
                    .section("GA")
                    .rowName("A")
                    .seatNumber(i + 1)
                    .status(SeatStatus.AVAILABLE)
                    .build());
        }
        return seats;
    }

    @Nested
    @DisplayName("Reserve Tickets")
    class ReserveTickets {

        @Test
        void shouldReserveTicketsSuccessfully() throws InterruptedException {
            setupLockAndConfig();
            List<Seat> seats = createTestSeats(2);

            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(ticketTierRepository.findById(testTier.getId()))
                    .thenReturn(Optional.of(testTier));
            when(reservationRepository.sumTicketCountByUserAndEvent(
                    eq(testUser.getId()), eq(testEvent.getId()), anyList())).thenReturn(0L);
            when(seatRepository.findAvailableSeatsForUpdate(eq(testEvent.getId()), eq(testTier.getId()), any()))
                    .thenReturn(seats);
            when(ticketTierRepository.decrementAvailableQuantity(testTier.getId(), 2, 0L)).thenReturn(1);
            when(eventRepository.decrementAvailableTickets(testEvent.getId(), 2)).thenReturn(1);
            when(seatRepository.updateSeatStatus(anyList(), eq(SeatStatus.RESERVED))).thenReturn(2);
            when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> {
                Reservation r = inv.getArgument(0);
                r.setId(UUID.randomUUID());
                return r;
            });

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(testEvent.getId())
                    .tierId(testTier.getId())
                    .quantity(2)
                    .build();

            ReservationResponse result = reservationService.reserveTickets(request, testUser);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(ReservationStatus.PENDING);
            assertThat(result.getTicketCount()).isEqualTo(2);
            verify(ticketTierRepository).decrementAvailableQuantity(testTier.getId(), 2, 0L);
            verify(eventRepository).decrementAvailableTickets(testEvent.getId(), 2);
        }

        @Test
        void shouldRejectWhenExceedingMaxSeatsPerRequest() throws InterruptedException {
            TicketProperties.ReservationConfig resConfig = new TicketProperties.ReservationConfig();
            resConfig.setMaxSeatsPerRequest(5);
            when(ticketProperties.getReservation()).thenReturn(resConfig);

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(testEvent.getId())
                    .tierId(testTier.getId())
                    .quantity(10)
                    .build();

            assertThatThrownBy(() -> reservationService.reserveTickets(request, testUser))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Cannot reserve more than");
        }

        @Test
        void shouldRejectWhenEventNotOnSale() throws InterruptedException {
            setupLockAndConfig();
            testEvent.setStatus(EventStatus.DRAFT);
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(testEvent.getId())
                    .tierId(testTier.getId())
                    .quantity(1)
                    .build();

            assertThatThrownBy(() -> reservationService.reserveTickets(request, testUser))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("not currently on sale");
        }

        @Test
        void shouldRejectWhenTicketLimitExceeded() throws InterruptedException {
            setupLockAndConfig();
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(ticketTierRepository.findById(testTier.getId()))
                    .thenReturn(Optional.of(testTier));
            when(reservationRepository.sumTicketCountByUserAndEvent(
                    eq(testUser.getId()), eq(testEvent.getId()), anyList())).thenReturn(3L);

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(testEvent.getId())
                    .tierId(testTier.getId())
                    .quantity(2)
                    .build();

            assertThatThrownBy(() -> reservationService.reserveTickets(request, testUser))
                    .isInstanceOf(TicketLimitExceededException.class);
        }

        @Test
        void shouldRejectWhenNoSeatsAvailable() throws InterruptedException {
            setupLockAndConfig();
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(ticketTierRepository.findById(testTier.getId()))
                    .thenReturn(Optional.of(testTier));
            when(reservationRepository.sumTicketCountByUserAndEvent(
                    eq(testUser.getId()), eq(testEvent.getId()), anyList())).thenReturn(0L);
            when(seatRepository.findAvailableSeatsForUpdate(eq(testEvent.getId()), eq(testTier.getId()), any()))
                    .thenReturn(Collections.emptyList());

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(testEvent.getId())
                    .tierId(testTier.getId())
                    .quantity(2)
                    .build();

            assertThatThrownBy(() -> reservationService.reserveTickets(request, testUser))
                    .isInstanceOf(SeatUnavailableException.class);
        }

        @Test
        void shouldHandleAssignedSeating() throws InterruptedException {
            setupLockAndConfig();
            List<Seat> seats = createTestSeats(2);
            List<UUID> seatIds = seats.stream().map(Seat::getId).toList();

            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(ticketTierRepository.findById(testTier.getId()))
                    .thenReturn(Optional.of(testTier));
            when(reservationRepository.sumTicketCountByUserAndEvent(
                    eq(testUser.getId()), eq(testEvent.getId()), anyList())).thenReturn(0L);
            when(seatRepository.findAvailableSeatsForUpdate(testEvent.getId(), seatIds))
                    .thenReturn(seats);
            when(ticketTierRepository.decrementAvailableQuantity(testTier.getId(), 2, 0L)).thenReturn(1);
            when(eventRepository.decrementAvailableTickets(testEvent.getId(), 2)).thenReturn(1);
            when(seatRepository.updateSeatStatus(anyList(), eq(SeatStatus.RESERVED))).thenReturn(2);
            when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> {
                Reservation r = inv.getArgument(0);
                r.setId(UUID.randomUUID());
                return r;
            });

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(testEvent.getId())
                    .tierId(testTier.getId())
                    .seatIds(seatIds)
                    .quantity(2)
                    .build();

            ReservationResponse result = reservationService.reserveTickets(request, testUser);

            assertThat(result).isNotNull();
            verify(seatRepository).findAvailableSeatsForUpdate(testEvent.getId(), seatIds);
        }
    }

    @Nested
    @DisplayName("Get Reservations")
    class GetReservations {
        @Test
        void shouldGetUserReservations() {
            Reservation reservation = Reservation.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .status(ReservationStatus.PENDING)
                    .totalAmount(new BigDecimal("100.00"))
                    .currency("USD")
                    .ticketCount(2)
                    .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                    .items(new ArrayList<>())
                    .build();

            when(reservationRepository.findByUserIdOrderByCreatedAtDesc(testUser.getId()))
                    .thenReturn(List.of(reservation));

            List<ReservationResponse> result = reservationService.getUserReservations(testUser.getId());

            assertThat(result).hasSize(1);
            assertThat(result.getFirst().getTicketCount()).isEqualTo(2);
        }

        @Test
        void shouldRejectAccessToOtherUserReservation() {
            User otherUser = new User();
            otherUser.setId(UUID.randomUUID());

            Reservation reservation = Reservation.builder()
                    .id(UUID.randomUUID())
                    .user(otherUser)
                    .event(testEvent)
                    .status(ReservationStatus.PENDING)
                    .totalAmount(new BigDecimal("100"))
                    .currency("USD")
                    .ticketCount(1)
                    .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                    .items(new ArrayList<>())
                    .build();

            when(reservationRepository.findByIdWithDetails(reservation.getId()))
                    .thenReturn(Optional.of(reservation));

            assertThatThrownBy(() -> reservationService.getReservation(reservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Not authorized");
        }
    }

    @Nested
    @DisplayName("Cancel Reservation")
    class CancelReservation {
        @Test
        void shouldCancelPendingReservation() {
            Seat seat = Seat.builder().id(UUID.randomUUID()).build();
            ReservationItem item = ReservationItem.builder()
                    .id(UUID.randomUUID())
                    .seat(seat)
                    .tier(testTier)
                    .priceAtBooking(new BigDecimal("50.00"))
                    .status(ReservationItemStatus.RESERVED)
                    .build();

            Reservation reservation = Reservation.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .status(ReservationStatus.PENDING)
                    .totalAmount(new BigDecimal("50.00"))
                    .currency("USD")
                    .ticketCount(1)
                    .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                    .items(new ArrayList<>(List.of(item)))
                    .build();
            item.setReservation(reservation);

            TicketProperties.SeatConfig seatConfig = new TicketProperties.SeatConfig();
            seatConfig.setWebsocketUpdateEnabled(false);
            when(ticketProperties.getSeat()).thenReturn(seatConfig);

            when(reservationRepository.findByIdWithDetails(reservation.getId()))
                    .thenReturn(Optional.of(reservation));
            when(seatRepository.updateSeatStatus(anyList(), eq(SeatStatus.AVAILABLE))).thenReturn(1);
            when(ticketTierRepository.incrementAvailableQuantity(any(UUID.class), anyInt())).thenReturn(1);
            when(eventRepository.incrementAvailableTickets(any(UUID.class), anyInt())).thenReturn(1);
            when(reservationRepository.save(any(Reservation.class))).thenReturn(reservation);

            ReservationResponse result = reservationService.cancelReservation(reservation.getId(), testUser.getId());

            assertThat(result).isNotNull();
            verify(seatRepository).updateSeatStatus(anyList(), eq(SeatStatus.AVAILABLE));
            verify(ticketTierRepository).incrementAvailableQuantity(any(), eq(1));
            verify(eventRepository).incrementAvailableTickets(testEvent.getId(), 1);
        }

        @Test
        void shouldRejectCancelOfConfirmedReservation() {
            Reservation reservation = Reservation.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .status(ReservationStatus.CONFIRMED)
                    .totalAmount(new BigDecimal("50.00"))
                    .currency("USD")
                    .ticketCount(1)
                    .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                    .items(new ArrayList<>())
                    .build();

            when(reservationRepository.findByIdWithDetails(reservation.getId()))
                    .thenReturn(Optional.of(reservation));

            assertThatThrownBy(() -> reservationService.cancelReservation(reservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("PENDING");
        }
    }

    @Nested
    @DisplayName("Confirm Reservation")
    class ConfirmReservation {
        @Test
        void shouldConfirmReservation() {
            Seat seat = Seat.builder().id(UUID.randomUUID()).build();
            ReservationItem item = ReservationItem.builder()
                    .id(UUID.randomUUID())
                    .seat(seat)
                    .tier(testTier)
                    .priceAtBooking(new BigDecimal("50.00"))
                    .status(ReservationItemStatus.RESERVED)
                    .build();

            Reservation reservation = Reservation.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .status(ReservationStatus.PENDING)
                    .totalAmount(new BigDecimal("50.00"))
                    .currency("USD")
                    .ticketCount(1)
                    .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                    .items(new ArrayList<>(List.of(item)))
                    .build();
            item.setReservation(reservation);

            TicketProperties.SeatConfig seatConfig = new TicketProperties.SeatConfig();
            seatConfig.setWebsocketUpdateEnabled(false);
            when(ticketProperties.getSeat()).thenReturn(seatConfig);

            when(reservationRepository.findByIdWithDetails(reservation.getId()))
                    .thenReturn(Optional.of(reservation));
            when(seatRepository.updateSeatStatus(anyList(), eq(SeatStatus.SOLD))).thenReturn(1);
            when(reservationRepository.save(any(Reservation.class))).thenReturn(reservation);

            reservationService.confirmReservation(reservation.getId());

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
            assertThat(reservation.getConfirmedAt()).isNotNull();
            verify(seatRepository).updateSeatStatus(anyList(), eq(SeatStatus.SOLD));
        }

        @Test
        void shouldAutoTransitionToSoldOutWhenNoTicketsRemain() {
            testEvent.setAvailableTickets(0);
            Seat seat = Seat.builder().id(UUID.randomUUID()).build();
            ReservationItem item = ReservationItem.builder()
                    .id(UUID.randomUUID())
                    .seat(seat)
                    .tier(testTier)
                    .priceAtBooking(new BigDecimal("50.00"))
                    .status(ReservationItemStatus.RESERVED)
                    .build();

            Reservation reservation = Reservation.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .status(ReservationStatus.PENDING)
                    .totalAmount(new BigDecimal("50.00"))
                    .currency("USD")
                    .ticketCount(1)
                    .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                    .items(new ArrayList<>(List.of(item)))
                    .build();
            item.setReservation(reservation);

            TicketProperties.SeatConfig seatConfig = new TicketProperties.SeatConfig();
            seatConfig.setWebsocketUpdateEnabled(false);
            when(ticketProperties.getSeat()).thenReturn(seatConfig);

            when(reservationRepository.findByIdWithDetails(reservation.getId()))
                    .thenReturn(Optional.of(reservation));
            when(seatRepository.updateSeatStatus(anyList(), eq(SeatStatus.SOLD))).thenReturn(1);
            when(reservationRepository.save(any(Reservation.class))).thenReturn(reservation);
            when(eventRepository.save(any(Event.class))).thenReturn(testEvent);

            reservationService.confirmReservation(reservation.getId());

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
            assertThat(testEvent.getStatus()).isEqualTo(EventStatus.SOLD_OUT);
            verify(eventRepository).save(testEvent);
        }
    }

    @Nested
    @DisplayName("Queue Gating")
    class QueueGating {

        @Test
        void shouldRejectWhenQueueEnabledAndNoActiveEntry() throws InterruptedException {
            setupLockAndConfig();
            testEvent.setQueueEnabled(true);
            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(queueEntryRepository.findByUserIdAndEventId(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.empty());

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(testEvent.getId())
                    .tierId(testTier.getId())
                    .quantity(1)
                    .build();

            assertThatThrownBy(() -> reservationService.reserveTickets(request, testUser))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("queue");
        }

        @Test
        void shouldAllowWhenQueueEnabledAndHasActiveEntry() throws InterruptedException {
            setupLockAndConfig();
            testEvent.setQueueEnabled(true);
            List<Seat> seats = createTestSeats(1);

            QueueEntry activeEntry = QueueEntry.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .status(QueueStatus.ACTIVE)
                    .build();

            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(queueEntryRepository.findByUserIdAndEventId(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.of(activeEntry));
            when(ticketTierRepository.findById(testTier.getId()))
                    .thenReturn(Optional.of(testTier));
            when(reservationRepository.sumTicketCountByUserAndEvent(
                    eq(testUser.getId()), eq(testEvent.getId()), anyList())).thenReturn(0L);
            when(seatRepository.findAvailableSeatsForUpdate(eq(testEvent.getId()), eq(testTier.getId()), any()))
                    .thenReturn(seats);
            when(ticketTierRepository.decrementAvailableQuantity(testTier.getId(), 1, 0L)).thenReturn(1);
            when(eventRepository.decrementAvailableTickets(testEvent.getId(), 1)).thenReturn(1);
            when(seatRepository.updateSeatStatus(anyList(), eq(SeatStatus.RESERVED))).thenReturn(1);
            when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> {
                Reservation r = inv.getArgument(0);
                r.setId(UUID.randomUUID());
                return r;
            });

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(testEvent.getId())
                    .tierId(testTier.getId())
                    .quantity(1)
                    .build();

            ReservationResponse result = reservationService.reserveTickets(request, testUser);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(ReservationStatus.PENDING);
        }

        @Test
        void shouldRejectWhenQueueEntryNotActive() throws InterruptedException {
            setupLockAndConfig();
            testEvent.setQueueEnabled(true);

            QueueEntry waitingEntry = QueueEntry.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .status(QueueStatus.WAITING)
                    .build();

            when(eventRepository.findByIdWithDetails(testEvent.getId()))
                    .thenReturn(Optional.of(testEvent));
            when(queueEntryRepository.findByUserIdAndEventId(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.of(waitingEntry));

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(testEvent.getId())
                    .tierId(testTier.getId())
                    .quantity(1)
                    .build();

            assertThatThrownBy(() -> reservationService.reserveTickets(request, testUser))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("queue");
        }
    }

    @Nested
    @DisplayName("Release Reservation")
    class ReleaseReservation {

        @Test
        void shouldTransitionFromSoldOutBackToOnSale() {
            testEvent.setStatus(EventStatus.SOLD_OUT);
            testEvent.setAvailableTickets(0);

            Seat seat = Seat.builder().id(UUID.randomUUID()).build();
            ReservationItem item = ReservationItem.builder()
                    .id(UUID.randomUUID())
                    .seat(seat)
                    .tier(testTier)
                    .priceAtBooking(new BigDecimal("50.00"))
                    .status(ReservationItemStatus.RESERVED)
                    .build();

            Reservation reservation = Reservation.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .status(ReservationStatus.PENDING)
                    .totalAmount(new BigDecimal("50.00"))
                    .currency("USD")
                    .ticketCount(1)
                    .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                    .items(new ArrayList<>(List.of(item)))
                    .build();
            item.setReservation(reservation);

            TicketProperties.SeatConfig seatConfig = new TicketProperties.SeatConfig();
            seatConfig.setWebsocketUpdateEnabled(false);
            when(ticketProperties.getSeat()).thenReturn(seatConfig);

            when(seatRepository.updateSeatStatus(anyList(), eq(SeatStatus.AVAILABLE))).thenReturn(1);
            when(ticketTierRepository.incrementAvailableQuantity(any(UUID.class), anyInt())).thenReturn(1);
            when(eventRepository.incrementAvailableTickets(any(UUID.class), anyInt())).thenReturn(1);

            // After incrementing, event now has tickets - mock findById to return event with available tickets > 0
            Event refreshedEvent = Event.builder()
                    .id(testEvent.getId())
                    .status(EventStatus.SOLD_OUT)
                    .availableTickets(1)
                    .build();
            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(refreshedEvent));
            when(eventRepository.save(any(Event.class))).thenReturn(refreshedEvent);
            when(reservationRepository.save(any(Reservation.class))).thenReturn(reservation);

            reservationService.releaseReservation(reservation);

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
            assertThat(refreshedEvent.getStatus()).isEqualTo(EventStatus.ON_SALE);
            verify(eventRepository).save(refreshedEvent);
        }
    }
}
