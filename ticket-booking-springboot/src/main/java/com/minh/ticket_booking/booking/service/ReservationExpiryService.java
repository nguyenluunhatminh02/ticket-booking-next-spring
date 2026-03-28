package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.repository.PaymentRepository;
import com.minh.ticket_booking.booking.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationExpiryService {

    private final ReservationRepository reservationRepository;
    private final ReservationService reservationService;
    private final PaymentRepository paymentRepository;

    /**
     * Scheduled task to clean up expired PENDING reservations.
     * Runs every 60 seconds. Skips reservations with an active PENDING payment.
     */
    @Scheduled(fixedRate = 60000)
    @Transactional
    public void expireReservations() {
        List<Reservation> expired = reservationRepository.findExpiredReservations(
                ReservationStatus.PENDING, Instant.now());

        if (expired.isEmpty()) return;

        log.info("Found {} expired reservations to check", expired.size());

        for (Reservation reservation : expired) {
            try {
                // Don't expire if there's an active pending payment
                boolean hasPendingPayment = !paymentRepository.findByReservationIdAndStatusIn(
                        reservation.getId(), List.of(PaymentStatus.PENDING)).isEmpty();
                if (hasPendingPayment) {
                    log.debug("Skipping expiry for reservation {} — has pending payment", reservation.getId());
                    continue;
                }

                reservationService.releaseReservation(reservation);
                log.info("Released expired reservation: {}", reservation.getId());
            } catch (Exception e) {
                log.error("Failed to release reservation {}: {}", reservation.getId(), e.getMessage());
            }
        }
    }
}
