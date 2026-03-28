package com.minh.ticket_booking.booking.service.saga;

import com.minh.ticket_booking.booking.entity.BookingSaga;
import com.minh.ticket_booking.booking.entity.SagaStep;
import com.minh.ticket_booking.booking.entity.enums.SagaStatus;
import com.minh.ticket_booking.booking.entity.enums.SagaStepStatus;
import com.minh.ticket_booking.booking.repository.BookingSagaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/**
 * Saga Orchestrator — coordinates the execution of saga steps and triggers
 * compensations in reverse order when a step fails.
 *
 * Design Pattern: Orchestration-based Saga
 *
 * Flow:
 *   Step 1: RESERVE_SEATS → Reserve seats, lock inventory
 *   Step 2: PROCESS_PAYMENT → Charge payment provider
 *   Step 3: ISSUE_TICKETS → Generate tickets + QR codes
 *
 * Compensation (reverse order):
 *   Compensate Step 3: Cancel issued tickets
 *   Compensate Step 2: Refund payment
 *   Compensate Step 1: Release reserved seats, restore inventory
 *
 * Each SagaStepHandler is a Strategy that knows how to execute and compensate.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SagaOrchestrator {

    private final List<SagaStepHandler> stepHandlers;
    private final BookingSagaRepository sagaRepository;

    /**
     * Execute the saga: run each step in order.
     * If any step fails, trigger compensation of all completed steps in reverse.
     */
    public BookingSaga executeSaga(BookingSaga saga) {
        log.info("Starting saga: {} for user {}", saga.getId(), saga.getUserId());

        List<SagaStep> steps = saga.getSteps().stream()
                .sorted(Comparator.comparingInt(SagaStep::getStepOrder))
                .toList();

        for (SagaStep step : steps) {
            SagaStepHandler handler = findHandler(step.getStepName());
            if (handler == null) {
                failStep(step, "No handler found for step: " + step.getStepName());
                compensate(saga);
                return sagaRepository.save(saga);
            }

            try {
                step.setStatus(SagaStepStatus.IN_PROGRESS);
                saga.setCurrentStep(step.getStepName());
                sagaRepository.save(saga);

                log.info("Saga {} — executing step {}: {}", saga.getId(), step.getStepOrder(), step.getStepName());
                handler.execute(saga, step);

                step.setStatus(SagaStepStatus.COMPLETED);
                step.setCompletedAt(Instant.now());
                sagaRepository.save(saga);

                updateSagaStatusAfterStep(saga, step);

            } catch (Exception e) {
                log.error("Saga {} — step {} FAILED: {}", saga.getId(), step.getStepName(), e.getMessage(), e);
                failStep(step, e.getMessage());
                saga.setFailureReason("Step [" + step.getStepName() + "] failed: " + e.getMessage());
                sagaRepository.save(saga);

                compensate(saga);
                return sagaRepository.save(saga);
            }
        }

        // All steps completed
        saga.setStatus(SagaStatus.COMPLETED);
        saga.setCompletedAt(Instant.now());
        saga.setCurrentStep("DONE");
        log.info("Saga {} completed successfully", saga.getId());
        return sagaRepository.save(saga);
    }

    /**
     * Compensate: run compensation for all completed steps in reverse order.
     */
    public void compensate(BookingSaga saga) {
        log.warn("Saga {} — starting compensation", saga.getId());
        saga.setStatus(SagaStatus.COMPENSATION_IN_PROGRESS);
        sagaRepository.save(saga);

        StringBuilder compensationLog = new StringBuilder();

        List<SagaStep> completedSteps = saga.getSteps().stream()
                .filter(s -> s.getStatus() == SagaStepStatus.COMPLETED)
                .sorted(Comparator.comparingInt(SagaStep::getStepOrder).reversed())
                .toList();

        for (SagaStep step : completedSteps) {
            SagaStepHandler handler = findHandler(step.getStepName());
            if (handler == null) {
                log.error("No handler for compensating step: {}", step.getStepName());
                continue;
            }

            try {
                step.setStatus(SagaStepStatus.COMPENSATING);
                sagaRepository.save(saga);

                log.info("Saga {} — compensating step {}: {}", saga.getId(), step.getStepOrder(), step.getStepName());
                handler.compensate(saga, step);

                step.setStatus(SagaStepStatus.COMPENSATED);
                step.setCompensated(true);
                step.setCompensationDetails("Compensated successfully at " + Instant.now());
                compensationLog.append("[").append(step.getStepName()).append("] compensated OK; ");

            } catch (Exception e) {
                log.error("Saga {} — compensation FAILED for step {}: {}",
                        saga.getId(), step.getStepName(), e.getMessage(), e);
                step.setCompensationDetails("Compensation failed: " + e.getMessage());
                compensationLog.append("[").append(step.getStepName()).append("] compensation FAILED: ")
                        .append(e.getMessage()).append("; ");
            }
        }

        saga.setCompensationDetails(compensationLog.toString());
        saga.setStatus(SagaStatus.COMPENSATED);
        saga.setCompletedAt(Instant.now());
        sagaRepository.save(saga);
        log.info("Saga {} — compensation complete: {}", saga.getId(), compensationLog);
    }

    private SagaStepHandler findHandler(String stepName) {
        return stepHandlers.stream()
                .filter(h -> h.getStepName().equals(stepName))
                .findFirst()
                .orElse(null);
    }

    private void failStep(SagaStep step, String reason) {
        step.setStatus(SagaStepStatus.FAILED);
        step.setFailureReason(reason);
        step.setCompletedAt(Instant.now());
    }

    private void updateSagaStatusAfterStep(BookingSaga saga, SagaStep step) {
        switch (step.getStepName()) {
            case ReserveSeatsStepHandler.STEP_NAME -> saga.setStatus(SagaStatus.RESERVATION_COMPLETED);
            case ProcessPaymentStepHandler.STEP_NAME -> saga.setStatus(SagaStatus.PAYMENT_COMPLETED);
            case IssueTicketsStepHandler.STEP_NAME -> saga.setStatus(SagaStatus.TICKETS_ISSUED);
        }
    }
}
