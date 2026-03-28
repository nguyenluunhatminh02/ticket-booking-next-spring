package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.enums.SagaStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BookingSagaRepository extends JpaRepository<BookingSaga, UUID> {

    @Query("SELECT s FROM BookingSaga s LEFT JOIN FETCH s.steps WHERE s.id = :id")
    Optional<BookingSaga> findByIdWithSteps(@Param("id") UUID id);

    List<BookingSaga> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<BookingSaga> findByStatusIn(List<SagaStatus> statuses);

    @Query("SELECT s FROM BookingSaga s LEFT JOIN FETCH s.steps WHERE s.userId = :userId ORDER BY s.createdAt DESC")
    List<BookingSaga> findByUserIdWithSteps(@Param("userId") UUID userId);
}
