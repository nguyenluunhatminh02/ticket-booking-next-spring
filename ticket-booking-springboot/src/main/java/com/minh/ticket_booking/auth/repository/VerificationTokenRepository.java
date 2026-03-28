package com.minh.ticket_booking.auth.repository;

import com.minh.ticket_booking.auth.entity.VerificationToken;
import com.minh.ticket_booking.auth.entity.enums.TokenType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VerificationTokenRepository extends JpaRepository<VerificationToken, UUID> {
    Optional<VerificationToken> findByTokenHash(String tokenHash);

    @Query("SELECT t FROM VerificationToken t WHERE t.tokenHash = :token AND t.type = :tokenType")
    Optional<VerificationToken> findByTokenAndTokenType(@Param("token") String token, @Param("tokenType") TokenType tokenType);

    @Modifying
    @Query("DELETE FROM VerificationToken t WHERE t.user.id = :userId AND t.type = :type")
    void deleteByUserIdAndType(@Param("userId") UUID userId, @Param("type") TokenType type);

    @Modifying
    @Query("UPDATE VerificationToken t SET t.used = true WHERE t.user.id = :userId AND t.type = :type AND t.used = false")
    void invalidateTokensByUserIdAndType(@Param("userId") UUID userId, @Param("type") TokenType type);
}
