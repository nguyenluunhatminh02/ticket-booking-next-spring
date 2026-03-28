package com.minh.ticket_booking.booking.service.saga;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.request.ReserveTicketsRequest;
import com.minh.ticket_booking.booking.dto.request.SagaBookingRequest;
import com.minh.ticket_booking.booking.dto.response.SagaResponse;
import com.minh.ticket_booking.booking.dto.response.SagaStepResponse;
import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.SagaStep;
import com.minh.ticket_booking.booking.entity.enums.SagaStatus;
import com.minh.ticket_booking.booking.entity.enums.SagaStepStatus;
import com.minh.ticket_booking.booking.event.EventProducer;
import com.minh.ticket_booking.booking.event.KafkaEvents;
import com.minh.ticket_booking.booking.repository.BookingSagaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service for managing booking sagas.
 * Combines Saga Pattern with Strategy Pattern (step handlers are strategies).
 *
 * Design Patterns:
 * - Saga (Orchestration): Coordinates distributed transactions with compensation
 * - Strategy: Each step handler is a pluggable strategy
 * - Template Method: Saga execution follows a fixed algorithm, steps are interchangeable
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingSagaService {

    private final SagaOrchestrator orchestrator;
    private final BookingSagaRepository sagaRepository;
    private final ObjectMapper objectMapper;
    private final EventProducer eventProducer;

    /**
     * Start a new booking saga — the full Reserve → Pay → Issue flow.
     */
    @Transactional
    public SagaResponse startBookingSaga(SagaBookingRequest request, UUID userId) {
        log.info("Starting booking saga for user {} event {}", userId, request.getEventId());

        // Build the reservation request from saga request
        ReserveTicketsRequest reserveRequest = ReserveTicketsRequest.builder()
                .eventId(request.getEventId())
                .tierId(request.getTierId())
                .seatIds(request.getSeatIds())
                .quantity(request.getQuantity())
                .build();

        String reserveJson;
        try {
            reserveJson = objectMapper.writeValueAsString(reserveRequest);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize reserve request", e);
        }

        // Create saga entity with 3 steps
        BookingSaga saga = BookingSaga.builder()
                .userId(userId)
                .eventId(request.getEventId())
                .status(SagaStatus.STARTED)
                .currentStep(ReserveSeatsStepHandler.STEP_NAME)
                .build();

        SagaStep step1 = SagaStep.builder()
                .stepName(ReserveSeatsStepHandler.STEP_NAME)
                .stepOrder(1)
                .status(SagaStepStatus.PENDING)
                .request(reserveJson)
                .build();

        SagaStep step2 = SagaStep.builder()
                .stepName(ProcessPaymentStepHandler.STEP_NAME)
                .stepOrder(2)
                .status(SagaStepStatus.PENDING)
                .request("provider=" + request.getPaymentProvider())
                .build();

        SagaStep step3 = SagaStep.builder()
                .stepName(IssueTicketsStepHandler.STEP_NAME)
                .stepOrder(3)
                .status(SagaStepStatus.PENDING)
                .build();

        saga.addStep(step1);
        saga.addStep(step2);
        saga.addStep(step3);
        saga = sagaRepository.save(saga);

        // Execute the saga (orchestrator handles compensation on failure)
        saga = orchestrator.executeSaga(saga);

        // Publish saga completion/failure event
        publishSagaEvent(saga);

        return toSagaResponse(saga);
    }

    /**
     * Force compensation of a saga (manual rollback).
     */
    @Transactional
    public SagaResponse compensateSaga(UUID sagaId) {
        BookingSaga saga = sagaRepository.findByIdWithSteps(sagaId)
                .orElseThrow(() -> new ResourceNotFoundException("Saga", "id", sagaId));

        if (saga.getStatus() == SagaStatus.COMPENSATED) {
            log.info("Saga {} already compensated", sagaId);
            return toSagaResponse(saga);
        }

        orchestrator.compensate(saga);
        return toSagaResponse(sagaRepository.save(saga));
    }

    /**
     * Get saga details by ID.
     */
    @Transactional(readOnly = true)
    public SagaResponse getSaga(UUID sagaId) {
        BookingSaga saga = sagaRepository.findByIdWithSteps(sagaId)
                .orElseThrow(() -> new ResourceNotFoundException("Saga", "id", sagaId));
        return toSagaResponse(saga);
    }

    /**
     * Get all sagas for a user.
     */
    @Transactional(readOnly = true)
    public List<SagaResponse> getUserSagas(UUID userId) {
        return sagaRepository.findByUserIdWithSteps(userId).stream()
                .map(this::toSagaResponse)
                .collect(Collectors.toList());
    }

    // ─── Mapping ─────────────────────────────────────────────

    private SagaResponse toSagaResponse(BookingSaga saga) {
        List<SagaStepResponse> stepResponses = saga.getSteps().stream()
                .map(step -> SagaStepResponse.builder()
                        .stepName(step.getStepName())
                        .stepOrder(step.getStepOrder())
                        .status(step.getStatus().name())
                        .response(step.getResponse())
                        .failureReason(step.getFailureReason())
                        .compensated(step.isCompensated())
                        .compensationDetails(step.getCompensationDetails())
                        .createdAt(step.getCreatedAt())
                        .completedAt(step.getCompletedAt())
                        .build())
                .collect(Collectors.toList());

        return SagaResponse.builder()
                .sagaId(saga.getId())
                .userId(saga.getUserId())
                .eventId(saga.getEventId())
                .reservationId(saga.getReservationId())
                .paymentId(saga.getPaymentId())
                .status(saga.getStatus().name())
                .currentStep(saga.getCurrentStep())
                .failureReason(saga.getFailureReason())
                .compensationDetails(saga.getCompensationDetails())
                .steps(stepResponses)
                .createdAt(saga.getCreatedAt())
                .completedAt(saga.getCompletedAt())
                .build();
    }

    private void publishSagaEvent(BookingSaga saga) {
        try {
            String subject = saga.getStatus() == SagaStatus.COMPLETED
                    ? "Booking Saga Completed"
                    : "Booking Saga Failed (Compensated)";

            eventProducer.publishNotification(KafkaEvents.NotificationEvent.builder()
                    .type("SAGA")
                    .subject(subject)
                    .body("Saga " + saga.getId() + " status: " + saga.getStatus()
                            + (saga.getFailureReason() != null ? " | Reason: " + saga.getFailureReason() : ""))
                    .referenceId(saga.getId())
                    .build());
        } catch (Exception e) {
            log.warn("Failed to publish saga event: {}", e.getMessage());
        }
    }
}
