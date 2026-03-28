package com.minh.ticket_booking.auth.repository;

import com.minh.ticket_booking.auth.entity.LoginAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, UUID> {
    @Query("SELECT l FROM LoginAttempt l WHERE l.user.id = :userId AND l.attemptedAt > :since ORDER BY l.attemptedAt DESC")
    List<LoginAttempt> findRecentAttemptsByUserId(@Param("userId") UUID userId, @Param("since") Instant since);
}
