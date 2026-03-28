package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.QueueEntry;
import com.minh.ticket_booking.booking.entity.enums.QueueStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface QueueEntryRepository extends JpaRepository<QueueEntry, UUID> {

    Optional<QueueEntry> findByQueueToken(String queueToken);

    Optional<QueueEntry> findByUserIdAndEventId(UUID userId, UUID eventId);

    Optional<QueueEntry> findByUserIdAndEventIdAndStatusNotIn(UUID userId, UUID eventId, List<QueueStatus> excludedStatuses);

    List<QueueEntry> findByEventIdAndStatusOrderByPosition(UUID eventId, QueueStatus status);

    @Query("SELECT COUNT(q) FROM QueueEntry q WHERE q.event.id = :eventId AND q.status = :status AND q.position < :position")
    long countAheadInQueue(@Param("eventId") UUID eventId, @Param("status") QueueStatus status, @Param("position") int position);

    @Query("SELECT COUNT(q) FROM QueueEntry q WHERE q.event.id = :eventId AND q.status IN :statuses")
    long countByEventIdAndStatusIn(@Param("eventId") UUID eventId, @Param("statuses") List<QueueStatus> statuses);

    @Modifying
    @Query("UPDATE QueueEntry q SET q.status = 'EXPIRED' WHERE q.status = 'ACTIVE' AND q.expiresAt < :now")
    int expireActiveEntries(@Param("now") Instant now);
}
