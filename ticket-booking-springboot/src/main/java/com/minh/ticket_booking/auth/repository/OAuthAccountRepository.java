package com.minh.ticket_booking.auth.repository;

import com.minh.ticket_booking.auth.entity.OAuthAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OAuthAccountRepository extends JpaRepository<OAuthAccount, UUID> {
    Optional<OAuthAccount> findByProviderAndProviderUserId(String provider, String providerUserId);

    @Query("SELECT o FROM OAuthAccount o WHERE o.user.id = :userId")
    List<OAuthAccount> findByUserId(@Param("userId") UUID userId);

    boolean existsByProviderAndProviderUserId(String provider, String providerUserId);
}
