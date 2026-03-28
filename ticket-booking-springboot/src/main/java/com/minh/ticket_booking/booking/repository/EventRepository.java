package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EventRepository extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {

    @Query("SELECT e FROM Event e LEFT JOIN FETCH e.venue LEFT JOIN FETCH e.ticketTiers WHERE e.id = :id")
    Optional<Event> findByIdWithDetails(@Param("id") UUID id);

    Page<Event> findByStatusIn(List<EventStatus> statuses, Pageable pageable);

    List<Event> findByStatusIn(List<EventStatus> statuses);

    @Query(value = "SELECT * FROM events e WHERE " +
           "to_tsvector('english', COALESCE(e.name, '') || ' ' || COALESCE(e.artist_name, '') || ' ' || COALESCE(e.description, '')) " +
           "@@ plainto_tsquery('english', :query)",
           countQuery = "SELECT COUNT(*) FROM events e WHERE " +
           "to_tsvector('english', COALESCE(e.name, '') || ' ' || COALESCE(e.artist_name, '') || ' ' || COALESCE(e.description, '')) " +
           "@@ plainto_tsquery('english', :query)",
           nativeQuery = true)
    Page<Event> searchEvents(@Param("query") String query, Pageable pageable);

    @Modifying
    @Query("UPDATE Event e SET e.availableTickets = e.availableTickets - :count " +
           "WHERE e.id = :eventId AND e.availableTickets >= :count")
    int decrementAvailableTickets(@Param("eventId") UUID eventId, @Param("count") int count);

    @Modifying
    @Query("UPDATE Event e SET e.availableTickets = e.availableTickets + :count WHERE e.id = :eventId")
    int incrementAvailableTickets(@Param("eventId") UUID eventId, @Param("count") int count);

    // Advanced filtering
    @Query("SELECT e FROM Event e WHERE e.status IN :statuses " +
           "AND (:category IS NULL OR e.category = :category) " +
           "AND (:city IS NULL OR e.venue.city = :city) " +
           "AND (:fromDate IS NULL OR e.eventDate >= :fromDate) " +
           "AND (:toDate IS NULL OR e.eventDate <= :toDate)")
    Page<Event> findEventsWithFilters(@Param("statuses") List<EventStatus> statuses,
                                      @Param("category") EventCategory category,
                                      @Param("city") String city,
                                      @Param("fromDate") Instant fromDate,
                                      @Param("toDate") Instant toDate,
                                      Pageable pageable);

    // Admin: find all events regardless of status
    Page<Event> findAll(Pageable pageable);

    @Query("SELECT e FROM Event e WHERE e.createdBy.id = :userId")
    Page<Event> findByCreatedBy(@Param("userId") UUID userId, Pageable pageable);

    // --- Dashboard aggregation queries ---

    long countByStatus(EventStatus status);

    @Query("SELECT COALESCE(AVG(CASE WHEN e.totalTickets > 0 THEN " +
           "CAST((e.totalTickets - COALESCE(e.availableTickets, 0)) AS double) / e.totalTickets * 100.0 " +
           "ELSE 0 END), 0) FROM Event e WHERE e.totalTickets > 0")
    double calculateAverageOccupancy();

    @Query("SELECT e FROM Event e WHERE e.totalTickets > 0 " +
           "ORDER BY (e.totalTickets - COALESCE(e.availableTickets, 0)) DESC")
    List<Event> findTopSellingEvents(Pageable pageable);

    @Query("SELECT e FROM Event e WHERE e.eventDate < :cutoff AND e.status IN :statuses")
    List<Event> findEventsEndedBefore(@Param("cutoff") Instant cutoff,
                                      @Param("statuses") List<EventStatus> statuses);
}
