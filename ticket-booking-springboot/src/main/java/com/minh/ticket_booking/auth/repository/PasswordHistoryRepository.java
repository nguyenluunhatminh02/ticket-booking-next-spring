package com.minh.ticket_booking.auth.repository;

import com.minh.ticket_booking.auth.entity.PasswordHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PasswordHistoryRepository extends JpaRepository<PasswordHistory, UUID> {
    @Query(value = "SELECT * FROM password_history WHERE user_id = :userId ORDER BY created_at DESC LIMIT :limit", nativeQuery = true)
    List<PasswordHistory> findRecentByUserId(@Param("userId") UUID userId, @Param("limit") int limit);

    default List<PasswordHistory> findRecentPasswords(UUID userId, int limit) {
        return findRecentByUserId(userId, limit);
    }

    @Modifying
    @Query(value = "DELETE FROM password_history WHERE id IN (SELECT id FROM password_history WHERE user_id = :userId ORDER BY created_at DESC OFFSET :keepCount)", nativeQuery = true)
    void deleteOldPasswordHistory(@Param("userId") UUID userId, @Param("keepCount") int keepCount);

    default void deleteOldPasswords(UUID userId, int keepCount) {
        deleteOldPasswordHistory(userId, keepCount);
    }
}
