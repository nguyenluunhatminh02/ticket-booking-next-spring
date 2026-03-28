package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.service.EmailService;
import com.minh.ticket_booking.booking.dto.response.TicketResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private EmailService emailService;
    @Mock private TotpService totpService;
    @InjectMocks private TicketService ticketService;

    private User testUser;
    private Event testEvent;
    private Venue testVenue;
    private TicketTier testTier;
    private Seat testSeat;
    private Reservation testReservation;
    private Ticket testTicket;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(UUID.randomUUID());
        testUser.setEmail("user@test.com");
        testUser.setFirstName("John");
        testUser.setLastName("Doe");

        testVenue = Venue.builder().id(UUID.randomUUID()).name("Test Venue").city("HCM").build();

        testEvent = Event.builder()
                .id(UUID.randomUUID()).name("Test Concert").venue(testVenue)
                .category(EventCategory.CONCERT).status(EventStatus.ON_SALE)
                .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                .totalTickets(100).availableTickets(80)
                .build();

        testTier = TicketTier.builder()
                .id(UUID.randomUUID()).name("VIP").price(BigDecimal.valueOf(500000))
                .event(testEvent).build();

        testSeat = new Seat();
        testSeat.setId(UUID.randomUUID());
        testSeat.setSection("VIP");
        testSeat.setRowName("A");
        testSeat.setSeatNumber(1);
        testSeat.setTier(testTier);

        testReservation = Reservation.builder()
                .id(UUID.randomUUID()).user(testUser).event(testEvent)
                .currency("VND").build();

        ReservationItem item = ReservationItem.builder()
                .id(UUID.randomUUID()).reservation(testReservation)
                .tier(testTier).seat(testSeat)
                .priceAtBooking(BigDecimal.valueOf(500000)).build();
        testReservation.setItems(List.of(item));

        testTicket = new Ticket();
        testTicket.setId(UUID.randomUUID());
        testTicket.setTicketCode("TKT-ABC12345");
        testTicket.setUser(testUser);
        testTicket.setEvent(testEvent);
        testTicket.setTier(testTier);
        testTicket.setSeat(testSeat);
        testTicket.setStatus(TicketStatus.VALID);
        testTicket.setTierName("VIP");
        testTicket.setSeatLabel("VIP-A-1");
        testTicket.setPrice(BigDecimal.valueOf(500000));
        testTicket.setCurrency("VND");
        testTicket.setQrCodeData("TICKET:TKT-ABC12345|EVENT:" + testEvent.getId() + "|USER:" + testUser.getId());
        testTicket.setIssuedAt(Instant.now());
    }

    @Nested
    @DisplayName("Issue Tickets For Reservation")
    class IssueTickets {

        @Test
        @DisplayName("should issue tickets for each reservation item")
        void shouldIssueTicketsForReservation() {
            when(totpService.generateSecret()).thenReturn("dGVzdC1zZWNyZXQtZm9yLXRvdHAtZ2VuZXJhdGlvbg");
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> {
                Ticket t = inv.getArgument(0);
                t.setId(UUID.randomUUID());
                return t;
            });

            List<Ticket> tickets = ticketService.issueTicketsForReservation(testReservation);

            assertThat(tickets).hasSize(1);
            assertThat(tickets.getFirst().getTicketCode()).startsWith("TKT-");
            assertThat(tickets.getFirst().getStatus()).isEqualTo(TicketStatus.VALID);
            assertThat(tickets.getFirst().getEvent()).isEqualTo(testEvent);
            assertThat(tickets.getFirst().getUser()).isEqualTo(testUser);
            assertThat(tickets.getFirst().getQrCodeData()).contains("TICKET:");
            verify(ticketRepository, times(1)).save(any(Ticket.class));
        }

        @Test
        @DisplayName("should return empty list if no reservation items")
        void shouldReturnEmptyForNoItems() {
            testReservation.setItems(Collections.emptyList());

            List<Ticket> tickets = ticketService.issueTicketsForReservation(testReservation);

            assertThat(tickets).isEmpty();
            verify(ticketRepository, never()).save(any());
        }

        @Test
        @DisplayName("should return empty list if items is null")
        void shouldReturnEmptyForNullItems() {
            testReservation.setItems(null);

            List<Ticket> tickets = ticketService.issueTicketsForReservation(testReservation);

            assertThat(tickets).isEmpty();
        }

        @Test
        @DisplayName("should not fail if email sending fails")
        void shouldNotFailOnEmailError() {
            when(totpService.generateSecret()).thenReturn("dGVzdC1zZWNyZXQtZm9yLXRvdHAtZ2VuZXJhdGlvbg");
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));
            doThrow(new RuntimeException("SMTP error")).when(emailService)
                    .sendTicketConfirmationEmail(anyString(), anyString(), anyMap());

            List<Ticket> tickets = ticketService.issueTicketsForReservation(testReservation);

            assertThat(tickets).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Get My Tickets")
    class GetMyTickets {

        @Test
        @DisplayName("should return paginated tickets for user")
        void shouldReturnUserTickets() {
            Page<Ticket> page = new PageImpl<>(List.of(testTicket));
            when(ticketRepository.findByUserIdOrderByIssuedAtDesc(testUser.getId(), Pageable.unpaged()))
                    .thenReturn(page);

            Page<TicketResponse> result = ticketService.getMyTickets(testUser.getId(), Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().getFirst().getTicketCode()).isEqualTo("TKT-ABC12345");
        }
    }

    @Nested
    @DisplayName("Get Ticket By Code")
    class GetTicketByCode {

        @Test
        @DisplayName("should return ticket by code")
        void shouldReturnTicket() {
            when(ticketRepository.findByTicketCodeWithDetails("TKT-ABC12345"))
                    .thenReturn(Optional.of(testTicket));

            TicketResponse result = ticketService.getTicketByCode("TKT-ABC12345");

            assertThat(result.getTicketCode()).isEqualTo("TKT-ABC12345");
            assertThat(result.getStatus()).isEqualTo(TicketStatus.VALID);
        }

        @Test
        @DisplayName("should throw when ticket not found")
        void shouldThrowWhenNotFound() {
            when(ticketRepository.findByTicketCodeWithDetails("NO-EXIST"))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> ticketService.getTicketByCode("NO-EXIST"))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Cancel Ticket")
    class CancelTicket {

        @Test
        @DisplayName("should cancel a valid ticket")
        void shouldCancelValidTicket() {
            when(ticketRepository.findByTicketCode("TKT-ABC12345"))
                    .thenReturn(Optional.of(testTicket));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            TicketResponse result = ticketService.cancelTicket("TKT-ABC12345", testUser.getId());

            assertThat(result.getStatus()).isEqualTo(TicketStatus.CANCELLED);
            verify(ticketRepository).save(argThat(t -> t.getStatus() == TicketStatus.CANCELLED));
        }

        @Test
        @DisplayName("should throw when not authorized")
        void shouldThrowNotAuthorized() {
            when(ticketRepository.findByTicketCode("TKT-ABC12345"))
                    .thenReturn(Optional.of(testTicket));

            UUID otherUserId = UUID.randomUUID();
            assertThatThrownBy(() -> ticketService.cancelTicket("TKT-ABC12345", otherUserId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Not authorized");
        }

        @Test
        @DisplayName("should throw when ticket already used")
        void shouldThrowWhenAlreadyUsed() {
            testTicket.setStatus(TicketStatus.USED);
            when(ticketRepository.findByTicketCode("TKT-ABC12345"))
                    .thenReturn(Optional.of(testTicket));

            assertThatThrownBy(() -> ticketService.cancelTicket("TKT-ABC12345", testUser.getId()))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("should throw when ticket not found")
        void shouldThrowWhenNotFound() {
            when(ticketRepository.findByTicketCode("NO-EXIST"))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> ticketService.cancelTicket("NO-EXIST", testUser.getId()))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Generate QR Code")
    class GenerateQrCode {

        @Test
        @DisplayName("should generate QR code bytes")
        void shouldGenerateQrCode() {
            byte[] qrCode = ticketService.generateQrCodeImage("TEST-DATA", 200, 200);

            assertThat(qrCode).isNotNull().isNotEmpty();
            // PNG magic bytes
            assertThat(qrCode[0]).isEqualTo((byte) 0x89);
            assertThat(qrCode[1]).isEqualTo((byte) 0x50); // 'P'
        }
    }

    @Nested
    @DisplayName("Get Tickets By Event")
    class GetTicketsByEvent {

        @Test
        @DisplayName("should return tickets for event")
        void shouldReturnEventTickets() {
            Page<Ticket> page = new PageImpl<>(List.of(testTicket));
            when(ticketRepository.findByEventIdOrderByIssuedAtDesc(testEvent.getId(), Pageable.unpaged()))
                    .thenReturn(page);

            Page<TicketResponse> result = ticketService.getTicketsByEvent(testEvent.getId(), Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
        }
    }
}
