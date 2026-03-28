package com.minh.ticket_booking.auth.repository;

import com.minh.ticket_booking.auth.entity.MfaSecret;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface MfaSecretRepository extends JpaRepository<MfaSecret, UUID> {
    @Query("SELECT m FROM MfaSecret m WHERE m.user.id = :userId")
    Optional<MfaSecret> findByUserId(@Param("userId") UUID userId);

    @Query("SELECT m FROM MfaSecret m WHERE m.user.id = :userId AND m.enabled = :enabled")
    Optional<MfaSecret> findByUserIdAndEnabled(@Param("userId") UUID userId, @Param("enabled") boolean enabled);

    @Modifying
    @Query("DELETE FROM MfaSecret m WHERE m.user.id = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
