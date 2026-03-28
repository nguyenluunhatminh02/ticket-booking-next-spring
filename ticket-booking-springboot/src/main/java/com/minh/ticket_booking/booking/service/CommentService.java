package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.request.CreateCommentRequest;
import com.minh.ticket_booking.booking.dto.response.CommentResponse;
import com.minh.ticket_booking.booking.entity.Comment;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.Ticket;
import com.minh.ticket_booking.booking.repository.CommentRepository;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minh.ticket_booking.booking.exception.BookingException;

import java.util.List;
import java.util.UUID;

import org.springframework.web.util.HtmlUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentRepository commentRepository;
    private final EventRepository eventRepository;
    private final TicketRepository ticketRepository;

    /**
     * Check if a user is eligible to comment on an event.
     * Requirements: 1) User must have a ticket (VALID or USED) for the event
     *               2) Event status must be COMPLETED
     */
    @Transactional(readOnly = true)
    public boolean canUserComment(UUID eventId, UUID userId) {
        Event event = eventRepository.findById(eventId).orElse(null);
        if (event == null) return false;

        // Event must be COMPLETED
        if (event.getStatus() != com.minh.ticket_booking.booking.entity.enums.EventStatus.COMPLETED) {
            return false;
        }

        // User must have a ticket (VALID or USED) for this event
        return ticketRepository.existsByUserIdAndEventIdAndStatusIn(userId, eventId,
                List.of(com.minh.ticket_booking.booking.entity.enums.TicketStatus.USED,
                        com.minh.ticket_booking.booking.entity.enums.TicketStatus.VALID));
    }

    @Transactional
    @CacheEvict(value = "averageRating", key = "#eventId")
    public CommentResponse createComment(UUID eventId, CreateCommentRequest request, User user) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        // --- RESTRICTION: Only ticket holders can comment after event ends ---
        if (event.getStatus() != com.minh.ticket_booking.booking.entity.enums.EventStatus.COMPLETED) {
            throw new BookingException(
                    "Comments are only allowed after the event has ended",
                    HttpStatus.FORBIDDEN);
        }

        boolean hasTicket = ticketRepository.existsByUserIdAndEventIdAndStatusIn(
                user.getId(), eventId,
                List.of(com.minh.ticket_booking.booking.entity.enums.TicketStatus.USED,
                        com.minh.ticket_booking.booking.entity.enums.TicketStatus.VALID));

        if (!hasTicket) {
            throw new BookingException(
                    "Only ticket holders can comment on this event",
                    HttpStatus.FORBIDDEN);
        }

        Comment comment = new Comment();
        comment.setUser(user);
        comment.setEvent(event);
        comment.setContent(HtmlUtils.htmlEscape(request.getContent()));
        comment.setRating(request.getRating());

        // Auto-detect badge based on ticket purchase
        determineBadge(comment, user.getId(), eventId);

        // Handle parent/reply
        if (request.getParentId() != null && !request.getParentId().isBlank()) {
            Comment parent = commentRepository.findById(UUID.fromString(request.getParentId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Comment", "id", request.getParentId()));
            comment.setParent(parent);
        }

        commentRepository.save(comment);
        log.info("Comment created for event {} by user {}", eventId, user.getId());
        return BookingMapper.toCommentResponse(comment);
    }

    @Transactional
    public CommentResponse updateComment(UUID commentId, String content, UUID userId) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment", "id", commentId));

        if (!comment.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized to edit this comment", HttpStatus.FORBIDDEN);
        }

        comment.setContent(HtmlUtils.htmlEscape(content));
        comment.setEdited(true);
        commentRepository.save(comment);
        return BookingMapper.toCommentResponse(comment);
    }

    @Transactional
    public void deleteComment(UUID commentId, UUID userId) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment", "id", commentId));

        if (!comment.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized to delete this comment", HttpStatus.FORBIDDEN);
        }

        commentRepository.delete(comment);
        log.info("Comment deleted: {}", commentId);
    }

    @Transactional(readOnly = true)
    public Page<CommentResponse> getCommentsByEvent(UUID eventId, Pageable pageable) {
        return commentRepository.findByEventIdAndParentIsNullOrderByCreatedAtDesc(eventId, pageable)
                .map(BookingMapper::toCommentResponse);
    }

    @Cacheable(value = "averageRating", key = "#eventId")
    @Transactional(readOnly = true)
    public Double getAverageRating(UUID eventId) {
        return commentRepository.findAverageRatingByEventId(eventId);
    }

    /**
     * Determine badge type based on the user's highest ticket tier for this event.
     * VIP/VVIP ticket holders get special badges.
     */
    private void determineBadge(Comment comment, UUID userId, UUID eventId) {
        // Use targeted query instead of loading ALL user tickets
        Ticket eventTicket = ticketRepository.findFirstByUserIdAndEventIdOrderByIssuedAtDesc(userId, eventId)
                .orElse(null);

        if (eventTicket == null) {
            comment.setBadgeType("NONE");
            comment.setBadgeLabel(null);
            return;
        }

        String tierName = eventTicket.getTierName();
        if (tierName == null) tierName = "";

        String upperTier = tierName.toUpperCase();
        if (upperTier.contains("VVIP")) {
            comment.setBadgeType("VVIP");
            comment.setBadgeLabel("VVIP Attendee");
        } else if (upperTier.contains("VIP")) {
            comment.setBadgeType("VIP");
            comment.setBadgeLabel("VIP Attendee");
        } else {
            comment.setBadgeType("ATTENDEE");
            comment.setBadgeLabel("Verified Attendee");
        }
    }
}
