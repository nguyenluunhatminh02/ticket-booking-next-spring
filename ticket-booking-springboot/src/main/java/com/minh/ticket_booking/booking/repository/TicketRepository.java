package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.Ticket;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    Optional<Ticket> findByTicketCode(String ticketCode);

    Optional<Ticket> findByQrCodeData(String qrCodeData);

    List<Ticket> findByUserIdOrderByIssuedAtDesc(UUID userId);

    Page<Ticket> findByUserIdOrderByIssuedAtDesc(UUID userId, Pageable pageable);

    List<Ticket> findByReservationId(UUID reservationId);

    Page<Ticket> findByEventIdOrderByIssuedAtDesc(UUID eventId, Pageable pageable);

    List<Ticket> findByEventIdAndStatus(UUID eventId, TicketStatus status);

    @Query("SELECT COUNT(t) FROM Ticket t WHERE t.event.id = :eventId AND t.status = :status")
    long countByEventIdAndStatus(@Param("eventId") UUID eventId, @Param("status") TicketStatus status);

    @Query("SELECT t FROM Ticket t LEFT JOIN FETCH t.event LEFT JOIN FETCH t.tier LEFT JOIN FETCH t.seat WHERE t.ticketCode = :code")
    Optional<Ticket> findByTicketCodeWithDetails(@Param("code") String ticketCode);

    boolean existsByUserIdAndEventId(UUID userId, UUID eventId);

    boolean existsByUserIdAndEventIdAndStatus(UUID userId, UUID eventId, TicketStatus status);

    boolean existsByUserIdAndEventIdAndStatusIn(UUID userId, UUID eventId, List<TicketStatus> statuses);

    // Targeted query for badge detection: find user's ticket for specific event
    Optional<Ticket> findFirstByUserIdAndEventIdOrderByIssuedAtDesc(UUID userId, UUID eventId);
}
