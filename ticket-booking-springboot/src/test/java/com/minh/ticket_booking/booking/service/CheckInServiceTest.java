package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.booking.dto.request.CheckInRequest;
import com.minh.ticket_booking.booking.dto.response.CheckInResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.event.EventProducer;
import com.minh.ticket_booking.booking.repository.CheckInRepository;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import com.minh.ticket_booking.booking.service.checkin.CheckInValidationChain;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;

import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CheckInServiceTest {

    @Mock private CheckInRepository checkInRepository;
    @Mock private TicketRepository ticketRepository;
    @Mock private EventProducer eventProducer;
    @Mock private CheckInValidationChain validationChain;
    @Mock private TotpService totpService;
    @InjectMocks private CheckInService checkInService;

    private User adminUser;
    private Ticket validTicket;
    private Event testEvent;
    private CheckInRequest checkInRequest;

    @BeforeEach
    void setUp() {
        adminUser = new User();
        adminUser.setId(UUID.randomUUID());
        adminUser.setEmail("admin@test.com");

        testEvent = Event.builder().id(UUID.randomUUID()).name("Concert").build();

        User ticketOwner = new User();
        ticketOwner.setId(UUID.randomUUID());
        ticketOwner.setFirstName("John");
        ticketOwner.setLastName("Doe");
        ticketOwner.setEmail("john@test.com");

        validTicket = new Ticket();
        validTicket.setId(UUID.randomUUID());
        validTicket.setTicketCode("TKT-ABC12345");
        validTicket.setUser(ticketOwner);
        validTicket.setEvent(testEvent);
        validTicket.setStatus(TicketStatus.VALID);
        validTicket.setTierName("VIP");
        validTicket.setSeatLabel("A-1");

        checkInRequest = new CheckInRequest();
        checkInRequest.setTicketCode("TKT-ABC12345");
        checkInRequest.setLatitude(10.762622);
        checkInRequest.setLongitude(106.660172);
        checkInRequest.setDeviceInfo("Scanner-01");
    }

    @Nested
    @DisplayName("Check-In")
    class CheckInTests {

        @Test
        @DisplayName("should successfully check in a valid ticket")
        void shouldCheckInSuccessfully() {
            when(ticketRepository.findByTicketCode("TKT-ABC12345"))
                    .thenReturn(Optional.of(validTicket));
            when(validationChain.validate(validTicket)).thenReturn(Optional.empty());
            when(checkInRepository.save(any(CheckIn.class))).thenAnswer(inv -> {
                CheckIn c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            CheckInResponse result = checkInService.checkIn(checkInRequest, adminUser);

            assertThat(result.isSuccessful()).isTrue();
            assertThat(result.getFailureReason()).isNull();
            verify(ticketRepository).save(argThat(t -> t.getStatus() == TicketStatus.USED));
        }

        @Test
        @DisplayName("should fail when ticket not found")
        void shouldFailWhenTicketNotFound() {
            when(ticketRepository.findByTicketCode("INVALID"))
                    .thenReturn(Optional.empty());
            when(ticketRepository.findByQrCodeData("INVALID"))
                    .thenReturn(Optional.empty());

            checkInRequest.setTicketCode("INVALID");
            CheckInResponse result = checkInService.checkIn(checkInRequest, adminUser);

            assertThat(result.isSuccessful()).isFalse();
            assertThat(result.getFailureReason()).contains("not found");
        }

        @Test
        @DisplayName("should fail when ticket already used")
        void shouldFailWhenTicketUsed() {
            validTicket.setStatus(TicketStatus.USED);
            when(ticketRepository.findByTicketCode("TKT-ABC12345"))
                    .thenReturn(Optional.of(validTicket));
            when(validationChain.validate(validTicket)).thenReturn(Optional.of("Ticket already used"));
            when(checkInRepository.save(any(CheckIn.class))).thenAnswer(inv -> inv.getArgument(0));

            CheckInResponse result = checkInService.checkIn(checkInRequest, adminUser);

            assertThat(result.isSuccessful()).isFalse();
            assertThat(result.getFailureReason()).contains("already used");
        }

        @Test
        @DisplayName("should fail when ticket cancelled")
        void shouldFailWhenTicketCancelled() {
            validTicket.setStatus(TicketStatus.CANCELLED);
            when(ticketRepository.findByTicketCode("TKT-ABC12345"))
                    .thenReturn(Optional.of(validTicket));
            when(validationChain.validate(validTicket)).thenReturn(Optional.of("Ticket is cancelled"));
            when(checkInRepository.save(any(CheckIn.class))).thenAnswer(inv -> inv.getArgument(0));

            CheckInResponse result = checkInService.checkIn(checkInRequest, adminUser);

            assertThat(result.isSuccessful()).isFalse();
            assertThat(result.getFailureReason()).contains("cancelled");
        }

        @Test
        @DisplayName("should fail when ticket expired")
        void shouldFailWhenTicketExpired() {
            validTicket.setStatus(TicketStatus.EXPIRED);
            when(ticketRepository.findByTicketCode("TKT-ABC12345"))
                    .thenReturn(Optional.of(validTicket));
            when(validationChain.validate(validTicket)).thenReturn(Optional.of("Ticket is expired"));
            when(checkInRepository.save(any(CheckIn.class))).thenAnswer(inv -> inv.getArgument(0));

            CheckInResponse result = checkInService.checkIn(checkInRequest, adminUser);

            assertThat(result.isSuccessful()).isFalse();
            assertThat(result.getFailureReason()).contains("expired");
        }

        @Test
        @DisplayName("should fail on duplicate check-in")
        void shouldFailOnDuplicateCheckIn() {
            when(ticketRepository.findByTicketCode("TKT-ABC12345"))
                    .thenReturn(Optional.of(validTicket));
            when(validationChain.validate(validTicket)).thenReturn(Optional.of("Already checked in"));
            when(checkInRepository.save(any(CheckIn.class))).thenAnswer(inv -> inv.getArgument(0));

            CheckInResponse result = checkInService.checkIn(checkInRequest, adminUser);

            assertThat(result.isSuccessful()).isFalse();
            assertThat(result.getFailureReason()).contains("Already checked in");
        }

        @Test
        @DisplayName("should find ticket by QR code data when code not found")
        void shouldFindByQrData() {
            when(ticketRepository.findByTicketCode("QR-DATA"))
                    .thenReturn(Optional.empty());
            when(ticketRepository.findByQrCodeData("QR-DATA"))
                    .thenReturn(Optional.of(validTicket));
            when(validationChain.validate(validTicket)).thenReturn(Optional.empty());
            when(checkInRepository.save(any(CheckIn.class))).thenAnswer(inv -> {
                CheckIn c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            checkInRequest.setTicketCode("QR-DATA");
            CheckInResponse result = checkInService.checkIn(checkInRequest, adminUser);

            assertThat(result.isSuccessful()).isTrue();
        }
    }

    @Nested
    @DisplayName("Get Check-Ins By Event")
    class GetCheckIns {

        @Test
        @DisplayName("should return check-ins for event")
        void shouldReturnCheckIns() {
            CheckIn ci = CheckIn.builder()
                    .id(UUID.randomUUID()).ticket(validTicket).event(testEvent)
                    .checkedInBy(adminUser).successful(true).build();
            Page<CheckIn> page = new PageImpl<>(List.of(ci));
            when(checkInRepository.findByEventIdOrderByCheckedInAtDesc(testEvent.getId(), Pageable.unpaged()))
                    .thenReturn(page);

            Page<CheckInResponse> result = checkInService.getCheckInsByEvent(testEvent.getId(), Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Get Check-In Count")
    class GetCheckInCount {

        @Test
        @DisplayName("should return count of successful check-ins")
        void shouldReturnCount() {
            when(checkInRepository.countByEventIdAndSuccessfulTrue(testEvent.getId()))
                    .thenReturn(42L);

            long count = checkInService.getCheckInCount(testEvent.getId());

            assertThat(count).isEqualTo(42L);
        }
    }
}
