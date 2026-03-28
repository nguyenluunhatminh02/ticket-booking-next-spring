package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface CommentRepository extends JpaRepository<Comment, UUID> {

    Page<Comment> findByEventIdAndParentIsNullOrderByCreatedAtDesc(UUID eventId, Pageable pageable);

    Page<Comment> findByEventIdOrderByCreatedAtDesc(UUID eventId, Pageable pageable);

    @Query("SELECT AVG(c.rating) FROM Comment c WHERE c.event.id = :eventId AND c.rating IS NOT NULL")
    Double findAverageRatingByEventId(@Param("eventId") UUID eventId);

    long countByEventId(UUID eventId);

    boolean existsByUserIdAndEventId(UUID userId, UUID eventId);
}
