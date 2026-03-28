package com.minh.ticket_booking.booking.entity.enums;

/**
 * Status of an individual step within a saga.
 */
public enum SagaStepStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
    FAILED,
    COMPENSATING,
    COMPENSATED
}
