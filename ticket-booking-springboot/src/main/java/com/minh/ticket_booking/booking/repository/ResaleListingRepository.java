package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.ResaleListing;
import com.minh.ticket_booking.booking.entity.enums.ResaleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ResaleListingRepository extends JpaRepository<ResaleListing, UUID> {

    /** Find all active listings for an event */
    Page<ResaleListing> findByEventIdAndStatus(UUID eventId, ResaleStatus status, Pageable pageable);

    /** Find listings by seller */
    Page<ResaleListing> findBySellerIdOrderByCreatedAtDesc(UUID sellerId, Pageable pageable);

    /** Find listing by ID with all joins fetched */
    @Query("SELECT r FROM ResaleListing r " +
           "JOIN FETCH r.originalTicket t " +
           "JOIN FETCH r.event e " +
           "JOIN FETCH r.seller s " +
           "LEFT JOIN FETCH r.buyer " +
           "LEFT JOIN FETCH t.tier " +
           "LEFT JOIN FETCH t.seat " +
           "WHERE r.id = :id")
    Optional<ResaleListing> findByIdWithDetails(@Param("id") UUID id);

    /** Check if a ticket is already listed for resale */
    boolean existsByOriginalTicketIdAndStatusIn(UUID ticketId, List<ResaleStatus> statuses);

    /** Find expired locks that need to be released */
    @Query("SELECT r FROM ResaleListing r WHERE r.status = 'LOCKED' AND r.lockExpiresAt < :now")
    List<ResaleListing> findExpiredLocks(@Param("now") Instant now);

    /** Find listings for events that have passed (for auto-expiring) */
    @Query("SELECT r FROM ResaleListing r JOIN r.event e " +
           "WHERE r.status IN :statuses AND e.eventDate < :now")
    List<ResaleListing> findListingsForPastEvents(
            @Param("now") Instant now,
            @Param("statuses") List<ResaleStatus> statuses);

    /** Count active listings for an event */
    long countByEventIdAndStatus(UUID eventId, ResaleStatus status);

    /** Search listings across all events */
    @Query("SELECT r FROM ResaleListing r JOIN FETCH r.event e JOIN FETCH r.originalTicket t " +
           "LEFT JOIN FETCH t.tier LEFT JOIN FETCH t.seat " +
           "WHERE r.status = :status " +
           "ORDER BY r.createdAt DESC")
    Page<ResaleListing> findAllActiveListings(@Param("status") ResaleStatus status, Pageable pageable);
}
