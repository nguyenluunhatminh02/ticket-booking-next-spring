package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.config.TicketProperties;
import com.minh.ticket_booking.booking.dto.response.QueuePositionResponse;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.QueueEntry;
import com.minh.ticket_booking.booking.entity.Venue;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.QueueStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.exception.QueueException;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.repository.QueueEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QueueServiceTest {

    @Mock private QueueEntryRepository queueEntryRepository;
    @Mock private EventRepository eventRepository;
    @Mock private TicketProperties ticketProperties;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private RedisQueueService redisQueueService;

    @InjectMocks private QueueService queueService;

    private User testUser;
    private Event testEvent;
    private Venue testVenue;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(UUID.randomUUID());

        testVenue = Venue.builder()
                .id(UUID.randomUUID())
                .name("Venue")
                .city("HCMC")
                .country("VN")
                .capacity(500)
                .build();

        testEvent = Event.builder()
                .id(UUID.randomUUID())
                .name("Popular Concert")
                .venue(testVenue)
                .status(EventStatus.ON_SALE)
                .queueEnabled(true)
                .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                .totalTickets(1000)
                .availableTickets(1000)
                .maxTicketsPerUser(4)
                .build();
    }

    @Nested
    @DisplayName("Join Queue")
    class JoinQueue {

        @Test
        void shouldJoinQueueSuccessfully() {
            TicketProperties.QueueConfig qConfig = new TicketProperties.QueueConfig();
            qConfig.setActivationThreshold(50);
            qConfig.setActiveSlotDurationSeconds(900);
            when(ticketProperties.getQueue()).thenReturn(qConfig);

            when(redisQueueService.isAllowed(any(), any(), anyInt(), anyInt())).thenReturn(true);
            when(redisQueueService.atomicJoinQueue(any(), any())).thenReturn(11L);
            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));
            when(queueEntryRepository.findByUserIdAndEventId(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.empty());
            when(queueEntryRepository.countByEventIdAndStatusIn(eq(testEvent.getId()), anyList()))
                    .thenReturn(10L);
            when(queueEntryRepository.save(any(QueueEntry.class))).thenAnswer(inv -> {
                QueueEntry e = inv.getArgument(0);
                e.setId(UUID.randomUUID());
                return e;
            });

            QueuePositionResponse result = queueService.joinQueue(testEvent.getId(), testUser);

            assertThat(result).isNotNull();
            assertThat(result.getPosition()).isEqualTo(11);
            assertThat(result.getStatus()).isEqualTo(QueueStatus.ACTIVE); // auto-activated (under threshold)
        }

        @Test
        void shouldWaitWhenAboveThreshold() {
            TicketProperties.QueueConfig qConfig = new TicketProperties.QueueConfig();
            qConfig.setActivationThreshold(5);
            when(ticketProperties.getQueue()).thenReturn(qConfig);

            when(redisQueueService.isAllowed(any(), any(), anyInt(), anyInt())).thenReturn(true);
            when(redisQueueService.atomicJoinQueue(any(), any())).thenReturn(101L);
            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));
            when(queueEntryRepository.findByUserIdAndEventId(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.empty());
            when(queueEntryRepository.countByEventIdAndStatusIn(eq(testEvent.getId()), anyList()))
                    .thenReturn(100L);
            when(queueEntryRepository.save(any(QueueEntry.class))).thenAnswer(inv -> {
                QueueEntry e = inv.getArgument(0);
                e.setId(UUID.randomUUID());
                return e;
            });

            QueuePositionResponse result = queueService.joinQueue(testEvent.getId(), testUser);

            assertThat(result.getStatus()).isEqualTo(QueueStatus.WAITING);
        }

        @Test
        void shouldRejectIfAlreadyInQueue() {
            QueueEntry existing = QueueEntry.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .status(QueueStatus.WAITING)
                    .build();

            when(redisQueueService.isAllowed(any(), any(), anyInt(), anyInt())).thenReturn(true);
            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));
            when(queueEntryRepository.findByUserIdAndEventId(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.of(existing));

            assertThatThrownBy(() -> queueService.joinQueue(testEvent.getId(), testUser))
                    .isInstanceOf(QueueException.class)
                    .hasMessageContaining("already in the queue");
        }

        @Test
        void shouldRejectWhenQueueNotEnabled() {
            testEvent.setQueueEnabled(false);
            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));

            assertThatThrownBy(() -> queueService.joinQueue(testEvent.getId(), testUser))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("not enabled");
        }

        @Test
        void shouldRejectWhenEventNotOnSale() {
            testEvent.setStatus(EventStatus.DRAFT);
            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));

            assertThatThrownBy(() -> queueService.joinQueue(testEvent.getId(), testUser))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("not currently on sale");
        }

        @Test
        void shouldThrowWhenEventNotFound() {
            UUID id = UUID.randomUUID();
            when(eventRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> queueService.joinQueue(id, testUser))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Get Queue Position")
    class GetQueuePosition {
        @Test
        void shouldReturnPosition() {
            QueueEntry entry = QueueEntry.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .queueToken("token-123")
                    .position(5)
                    .status(QueueStatus.WAITING)
                    .joinedAt(Instant.now())
                    .build();

            when(queueEntryRepository.findByQueueToken("token-123")).thenReturn(Optional.of(entry));
            when(queueEntryRepository.countByEventIdAndStatusIn(eq(testEvent.getId()), anyList()))
                    .thenReturn(50L);

            QueuePositionResponse result = queueService.getQueuePosition("token-123");

            assertThat(result.getPosition()).isEqualTo(5);
            assertThat(result.getTotalInQueue()).isEqualTo(50);
            assertThat(result.getStatus()).isEqualTo(QueueStatus.WAITING);
        }

        @Test
        void shouldThrowForInvalidToken() {
            when(queueEntryRepository.findByQueueToken("invalid")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> queueService.getQueuePosition("invalid"))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Leave Queue")
    class LeaveQueue {
        @Test
        void shouldLeaveQueue() {
            QueueEntry entry = QueueEntry.builder()
                    .id(UUID.randomUUID())
                    .user(testUser)
                    .event(testEvent)
                    .queueToken("token-123")
                    .position(5)
                    .status(QueueStatus.WAITING)
                    .joinedAt(Instant.now())
                    .build();

            when(queueEntryRepository.findByQueueToken("token-123")).thenReturn(Optional.of(entry));
            when(queueEntryRepository.save(any(QueueEntry.class))).thenReturn(entry);

            queueService.leaveQueue("token-123", testUser.getId());

            assertThat(entry.getStatus()).isEqualTo(QueueStatus.EXPIRED);
            verify(queueEntryRepository).save(entry);
        }

        @Test
        void shouldRejectLeaveByOtherUser() {
            User otherUser = new User();
            otherUser.setId(UUID.randomUUID());

            QueueEntry entry = QueueEntry.builder()
                    .id(UUID.randomUUID())
                    .user(otherUser)
                    .event(testEvent)
                    .queueToken("token-123")
                    .status(QueueStatus.WAITING)
                    .joinedAt(Instant.now())
                    .build();

            when(queueEntryRepository.findByQueueToken("token-123")).thenReturn(Optional.of(entry));

            assertThatThrownBy(() -> queueService.leaveQueue("token-123", testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Not authorized");
        }
    }
}
