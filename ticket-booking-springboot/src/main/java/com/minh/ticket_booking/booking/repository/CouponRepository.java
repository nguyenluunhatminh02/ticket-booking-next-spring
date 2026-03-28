package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.Coupon;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CouponRepository extends JpaRepository<Coupon, UUID> {

    Optional<Coupon> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    List<Coupon> findByActiveTrue();

    Page<Coupon> findByActiveTrue(Pageable pageable);

    List<Coupon> findByEventId(UUID eventId);

    Page<Coupon> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
