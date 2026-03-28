package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.request.CreateCommentRequest;
import com.minh.ticket_booking.booking.dto.response.CommentResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.repository.CommentRepository;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.repository.TicketRepository;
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
class CommentServiceTest {

    @Mock private CommentRepository commentRepository;
    @Mock private EventRepository eventRepository;
    @Mock private TicketRepository ticketRepository;
    @InjectMocks private CommentService commentService;

    private User testUser;
    private Event testEvent;
    private Comment testComment;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(UUID.randomUUID());
        testUser.setFirstName("John");
        testUser.setLastName("Doe");

        testEvent = Event.builder().id(UUID.randomUUID()).name("Concert").build();

        testComment = new Comment();
        testComment.setId(UUID.randomUUID());
        testComment.setUser(testUser);
        testComment.setEvent(testEvent);
        testComment.setContent("Great event!");
        testComment.setRating(5);
        testComment.setEdited(false);
        testComment.setReplies(new ArrayList<>());
    }

    @Nested
    @DisplayName("Create Comment")
    class CreateComment {

        @Test
        @DisplayName("should create comment with VIP badge")
        void shouldCreateWithVipBadge() {
            CreateCommentRequest request = new CreateCommentRequest();
            request.setContent("Amazing!");
            request.setRating(5);

            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));

            Ticket vipTicket = new Ticket();
            vipTicket.setEvent(testEvent);
            vipTicket.setTierName("VIP Gold");
            vipTicket.setStatus(TicketStatus.VALID);
            when(ticketRepository.findFirstByUserIdAndEventIdOrderByIssuedAtDesc(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.of(vipTicket));

            when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> {
                Comment c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            CommentResponse result = commentService.createComment(testEvent.getId(), request, testUser);

            assertThat(result).isNotNull();
            verify(commentRepository).save(argThat(c ->
                    "VIP".equals(c.getBadgeType()) && c.getContent().equals("Amazing!")));
        }

        @Test
        @DisplayName("should create comment with VVIP badge")
        void shouldCreateWithVvipBadge() {
            CreateCommentRequest request = new CreateCommentRequest();
            request.setContent("Excellent!");
            request.setRating(5);

            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));

            Ticket vvipTicket = new Ticket();
            vvipTicket.setEvent(testEvent);
            vvipTicket.setTierName("VVIP Platinum");
            when(ticketRepository.findFirstByUserIdAndEventIdOrderByIssuedAtDesc(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.of(vvipTicket));

            when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> {
                Comment c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            commentService.createComment(testEvent.getId(), request, testUser);

            verify(commentRepository).save(argThat(c ->
                    "VVIP".equals(c.getBadgeType()) && "VVIP Attendee".equals(c.getBadgeLabel())));
        }

        @Test
        @DisplayName("should create comment with ATTENDEE badge for regular ticket")
        void shouldCreateWithAttendeeBadge() {
            CreateCommentRequest request = new CreateCommentRequest();
            request.setContent("Good show!");
            request.setRating(4);

            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));

            Ticket regularTicket = new Ticket();
            regularTicket.setEvent(testEvent);
            regularTicket.setTierName("General Admission");
            when(ticketRepository.findFirstByUserIdAndEventIdOrderByIssuedAtDesc(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.of(regularTicket));

            when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> {
                Comment c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            commentService.createComment(testEvent.getId(), request, testUser);

            verify(commentRepository).save(argThat(c ->
                    "ATTENDEE".equals(c.getBadgeType())));
        }

        @Test
        @DisplayName("should create comment with NONE badge for no ticket")
        void shouldCreateWithNoBadge() {
            CreateCommentRequest request = new CreateCommentRequest();
            request.setContent("Looks fun!");
            request.setRating(3);

            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));
            when(ticketRepository.findFirstByUserIdAndEventIdOrderByIssuedAtDesc(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.empty());
            when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> {
                Comment c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            commentService.createComment(testEvent.getId(), request, testUser);

            verify(commentRepository).save(argThat(c -> "NONE".equals(c.getBadgeType())));
        }

        @Test
        @DisplayName("should throw when event not found")
        void shouldThrowWhenEventNotFound() {
            CreateCommentRequest request = new CreateCommentRequest();
            request.setContent("test");
            UUID fakeId = UUID.randomUUID();
            when(eventRepository.findById(fakeId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> commentService.createComment(fakeId, request, testUser))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("should create reply comment")
        void shouldCreateReply() {
            CreateCommentRequest request = new CreateCommentRequest();
            request.setContent("I agree!");
            request.setParentId(testComment.getId().toString());

            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));
            when(commentRepository.findById(testComment.getId())).thenReturn(Optional.of(testComment));
            when(ticketRepository.findFirstByUserIdAndEventIdOrderByIssuedAtDesc(testUser.getId(), testEvent.getId()))
                    .thenReturn(Optional.empty());
            when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> {
                Comment c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            commentService.createComment(testEvent.getId(), request, testUser);

            verify(commentRepository).save(argThat(c -> c.getParent() != null));
        }
    }

    @Nested
    @DisplayName("Update Comment")
    class UpdateComment {

        @Test
        @DisplayName("should update comment by owner")
        void shouldUpdateComment() {
            when(commentRepository.findById(testComment.getId())).thenReturn(Optional.of(testComment));
            when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> inv.getArgument(0));

            CommentResponse result = commentService.updateComment(testComment.getId(), "Updated!", testUser.getId());

            assertThat(result).isNotNull();
            verify(commentRepository).save(argThat(c ->
                    c.getContent().equals("Updated!") && c.getEdited()));
        }

        @Test
        @DisplayName("should throw when not owner")
        void shouldThrowWhenNotOwner() {
            when(commentRepository.findById(testComment.getId())).thenReturn(Optional.of(testComment));

            assertThatThrownBy(() -> commentService.updateComment(testComment.getId(), "hack", UUID.randomUUID()))
                    .isInstanceOf(BookingException.class);
        }
    }

    @Nested
    @DisplayName("Delete Comment")
    class DeleteComment {

        @Test
        @DisplayName("should delete comment by owner")
        void shouldDeleteComment() {
            when(commentRepository.findById(testComment.getId())).thenReturn(Optional.of(testComment));

            commentService.deleteComment(testComment.getId(), testUser.getId());

            verify(commentRepository).delete(testComment);
        }

        @Test
        @DisplayName("should throw when not owner")
        void shouldThrowWhenNotOwner() {
            when(commentRepository.findById(testComment.getId())).thenReturn(Optional.of(testComment));

            assertThatThrownBy(() -> commentService.deleteComment(testComment.getId(), UUID.randomUUID()))
                    .isInstanceOf(BookingException.class);
        }
    }

    @Nested
    @DisplayName("Get Comments")
    class GetComments {

        @Test
        @DisplayName("should return paginated comments for event")
        void shouldReturnComments() {
            Page<Comment> page = new PageImpl<>(List.of(testComment));
            when(commentRepository.findByEventIdAndParentIsNullOrderByCreatedAtDesc(testEvent.getId(), Pageable.unpaged()))
                    .thenReturn(page);

            Page<CommentResponse> result = commentService.getCommentsByEvent(testEvent.getId(), Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Get Average Rating")
    class GetAverageRating {

        @Test
        @DisplayName("should return average rating")
        void shouldReturnAverageRating() {
            when(commentRepository.findAverageRatingByEventId(testEvent.getId()))
                    .thenReturn(4.5);

            Double avg = commentService.getAverageRating(testEvent.getId());

            assertThat(avg).isEqualTo(4.5);
        }

        @Test
        @DisplayName("should return null when no ratings")
        void shouldReturnNullWhenNoRatings() {
            when(commentRepository.findAverageRatingByEventId(testEvent.getId()))
                    .thenReturn(null);

            Double avg = commentService.getAverageRating(testEvent.getId());

            assertThat(avg).isNull();
        }
    }
}
