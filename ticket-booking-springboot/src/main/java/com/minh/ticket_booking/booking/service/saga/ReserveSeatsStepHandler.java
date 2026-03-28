package com.minh.ticket_booking.booking.service.saga;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.minh.ticket_booking.booking.dto.request.ReserveTicketsRequest;
import com.minh.ticket_booking.booking.dto.response.ReservationResponse;
import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.SagaStep;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.repository.ReservationRepository;
import com.minh.ticket_booking.booking.service.ReservationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Saga Step 1: Reserve Seats
 *
 * Execute: Creates a reservation (locks seats, decrements inventory)
 * Compensate: Cancels reservation (releases seats, restores inventory)
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class ReserveSeatsStepHandler implements SagaStepHandler {

    public static final String STEP_NAME = "RESERVE_SEATS";

    private final ReservationService reservationService;
    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    @Override
    public String getStepName() {
        return STEP_NAME;
    }

    @Override
    public void execute(BookingSaga saga, SagaStep step) {
        try {
            ReserveTicketsRequest request = objectMapper.readValue(step.getRequest(), ReserveTicketsRequest.class);
            User user = userRepository.findById(saga.getUserId())
                    .orElseThrow(() -> new RuntimeException("User not found: " + saga.getUserId()));

            ReservationResponse response = reservationService.reserveTickets(request, user);
            saga.setReservationId(response.getId());
            step.setResponse(objectMapper.writeValueAsString(response));

            log.info("Saga {} — Step RESERVE_SEATS completed: reservationId={}", saga.getId(), response.getId());
        } catch (Exception e) {
            throw new RuntimeException("Reserve seats failed: " + e.getMessage(), e);
        }
    }

    @Override
    public void compensate(BookingSaga saga, SagaStep step) {
        if (saga.getReservationId() == null) {
            log.info("Saga {} — No reservation to compensate", saga.getId());
            return;
        }

        try {
            // Use releaseReservation directly to handle any status (PENDING, CONFIRMED, etc.)
            Reservation reservation = reservationRepository.findByIdWithDetails(saga.getReservationId())
                    .orElse(null);
            if (reservation == null) {
                log.info("Saga {} — Reservation {} not found, nothing to compensate",
                        saga.getId(), saga.getReservationId());
                return;
            }
            if (reservation.getStatus() == ReservationStatus.CANCELLED) {
                log.info("Saga {} — Reservation {} already cancelled", saga.getId(), saga.getReservationId());
                return;
            }
            reservationService.releaseReservation(reservation);
            log.info("Saga {} — COMPENSATED: Reservation {} released (was {}), seats restored",
                    saga.getId(), saga.getReservationId(), reservation.getStatus());
        } catch (Exception e) {
            log.error("Saga {} — Compensation failed for reservation {}: {}",
                    saga.getId(), saga.getReservationId(), e.getMessage());
            throw new RuntimeException("Compensation failed: " + e.getMessage(), e);
        }
    }
}
