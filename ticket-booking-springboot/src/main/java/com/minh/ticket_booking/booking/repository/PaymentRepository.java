package com.minh.ticket_booking.booking.repository;

import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByProviderPaymentId(String providerPaymentId);

    Optional<Payment> findByReservationId(UUID reservationId);

    List<Payment> findByReservationIdAndStatusIn(UUID reservationId, List<PaymentStatus> statuses);

    List<Payment> findByUserIdOrderByCreatedAtDesc(UUID userId);

    // --- Dashboard aggregation queries (avoid findAll + stream) ---

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.status = :status")
    BigDecimal sumAmountByStatus(@Param("status") PaymentStatus status);

    long countByStatus(PaymentStatus status);

    @Query(value = "SELECT CAST(p.completed_at AS date) AS day, " +
           "COALESCE(SUM(p.amount), 0) AS revenue, COUNT(p.id) AS tickets " +
           "FROM payments p WHERE p.status = 'COMPLETED' AND p.completed_at IS NOT NULL " +
           "GROUP BY day ORDER BY day DESC LIMIT 30",
           nativeQuery = true)
    List<Object[]> findRevenueByDay();
}
