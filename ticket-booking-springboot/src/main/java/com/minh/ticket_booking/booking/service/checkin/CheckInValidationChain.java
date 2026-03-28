package com.minh.ticket_booking.booking.service.checkin;

import com.minh.ticket_booking.booking.entity.Ticket;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Orchestrates the Chain of Responsibility for check-in validation.
 * Collects all CheckInValidator beans (ordered by @Order) and runs them sequentially.
 * Returns the first failure reason, or empty if all validations pass.
 *
 * New validators can be added by creating a @Component implementing CheckInValidator
 * with an @Order annotation — no modification to existing code needed (OCP).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CheckInValidationChain {

    private final List<CheckInValidator> validators;

    /**
     * Run all validators in order. Stops at first failure.
     *
     * @param ticket the ticket to validate
     * @return Optional containing failure reason, or empty if valid
     */
    public Optional<String> validate(Ticket ticket) {
        return validators.stream()
                .map(v -> v.validate(ticket))
                .filter(Objects::nonNull)
                .findFirst();
    }
}
