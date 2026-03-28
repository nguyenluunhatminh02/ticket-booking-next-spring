package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.CheckIn;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CheckInRepository extends JpaRepository<CheckIn, UUID> {

    Optional<CheckIn> findByTicketIdAndSuccessfulTrue(UUID ticketId);

    List<CheckIn> findByEventIdOrderByCheckedInAtDesc(UUID eventId);

    Page<CheckIn> findByEventIdOrderByCheckedInAtDesc(UUID eventId, Pageable pageable);

    long countByEventIdAndSuccessfulTrue(UUID eventId);

    boolean existsByTicketIdAndSuccessfulTrue(UUID ticketId);
}
