package com.minh.ticket_booking.booking.entity.enums;

/**
 * Status of a saga execution instance.
 * Used in the Orchestration Saga Pattern to track distributed transaction progress.
 */
public enum SagaStatus {
    STARTED,
    RESERVATION_COMPLETED,
    PAYMENT_COMPLETED,
    TICKETS_ISSUED,
    COMPLETED,
    COMPENSATION_IN_PROGRESS,
    COMPENSATED,
    FAILED
}
