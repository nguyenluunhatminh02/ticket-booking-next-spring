package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.Seat;
import com.minh.ticket_booking.booking.entity.enums.SeatStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface SeatRepository extends JpaRepository<Seat, UUID> {

    List<Seat> findByEventIdAndSection(UUID eventId, String section);

    @Query("SELECT s FROM Seat s WHERE s.event.id = :eventId")
    List<Seat> findByEventId(@Param("eventId") UUID eventId);

    @Query("SELECT s FROM Seat s WHERE s.event.id = :eventId AND s.status = 'AVAILABLE'")
    List<Seat> findAvailableByEventId(@Param("eventId") UUID eventId);

    // Pessimistic lock for assigned seating
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Seat s WHERE s.event.id = :eventId AND s.id IN :seatIds AND s.status = 'AVAILABLE'")
    List<Seat> findAvailableSeatsForUpdate(@Param("eventId") UUID eventId, @Param("seatIds") List<UUID> seatIds);

    // Pessimistic lock for general admission (auto-select)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Seat s WHERE s.event.id = :eventId AND s.tier.id = :tierId AND s.status = 'AVAILABLE' " +
           "ORDER BY s.section, s.rowName, s.seatNumber")
    List<Seat> findAvailableSeatsForUpdate(@Param("eventId") UUID eventId, @Param("tierId") UUID tierId, Pageable pageable);

    @Modifying
    @Query("UPDATE Seat s SET s.status = :status WHERE s.id IN :seatIds")
    int updateSeatStatus(@Param("seatIds") List<UUID> seatIds, @Param("status") SeatStatus status);

    @Query("SELECT COUNT(s) FROM Seat s WHERE s.event.id = :eventId AND s.status = :status")
    long countByEventIdAndStatus(@Param("eventId") UUID eventId, @Param("status") SeatStatus status);
}
