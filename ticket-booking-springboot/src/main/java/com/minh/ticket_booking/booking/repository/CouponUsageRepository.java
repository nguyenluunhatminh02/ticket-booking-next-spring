package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.CouponUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CouponUsageRepository extends JpaRepository<CouponUsage, UUID> {

    long countByCouponIdAndUserId(UUID couponId, UUID userId);

    List<CouponUsage> findByCouponId(UUID couponId);

    List<CouponUsage> findByUserId(UUID userId);

    List<CouponUsage> findByReservationId(UUID reservationId);
}
