package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    @Query("SELECT r FROM Reservation r LEFT JOIN FETCH r.items LEFT JOIN FETCH r.event e LEFT JOIN FETCH e.venue WHERE r.id = :id")
    Optional<Reservation> findByIdWithDetails(@Param("id") UUID id);

    List<Reservation> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<Reservation> findByUserIdAndEventId(UUID userId, UUID eventId);

    @Query("SELECT COALESCE(SUM(r.ticketCount), 0) FROM Reservation r " +
           "WHERE r.user.id = :userId AND r.event.id = :eventId AND r.status IN :statuses")
    long sumTicketCountByUserAndEvent(@Param("userId") UUID userId, @Param("eventId") UUID eventId,
                                      @Param("statuses") List<ReservationStatus> statuses);

    @Query("SELECT r FROM Reservation r WHERE r.status = :status AND r.expiresAt < :now")
    List<Reservation> findExpiredReservations(@Param("status") ReservationStatus status, @Param("now") Instant now);

    long countByStatus(ReservationStatus status);
}
