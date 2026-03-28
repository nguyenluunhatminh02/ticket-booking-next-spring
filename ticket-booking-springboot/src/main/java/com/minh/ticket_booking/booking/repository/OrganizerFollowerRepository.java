package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.OrganizerFollower;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrganizerFollowerRepository extends JpaRepository<OrganizerFollower, UUID> {

    Optional<OrganizerFollower> findByOrganizerIdAndUserId(UUID organizerId, UUID userId);

    boolean existsByOrganizerIdAndUserId(UUID organizerId, UUID userId);

    long countByOrganizerId(UUID organizerId);
}
