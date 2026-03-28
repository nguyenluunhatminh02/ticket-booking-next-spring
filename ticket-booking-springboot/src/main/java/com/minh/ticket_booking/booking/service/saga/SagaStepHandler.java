package com.minh.ticket_booking.booking.service.saga;

import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.SagaStep;

/**
 * Strategy interface for a saga step handler.
 *
 * Design Pattern: Strategy + Saga
 *
 * Each implementation handles one step in the booking saga:
 * - execute(): perform the forward action
 * - compensate(): undo the action if a later step fails
 */
public interface SagaStepHandler {

    /** Unique step name (used to route in orchestrator) */
    String getStepName();

    /** Execute the forward action of this step */
    void execute(BookingSaga saga, SagaStep step);

    /** Compensating action — undo what execute() did */
    void compensate(BookingSaga saga, SagaStep step);
}
