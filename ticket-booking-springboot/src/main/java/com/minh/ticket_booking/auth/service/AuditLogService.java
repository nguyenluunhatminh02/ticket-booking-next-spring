package com.minh.ticket_booking.auth.service;

import com.minh.ticket_booking.auth.dto.response.SecurityEventResponse;
import com.minh.ticket_booking.auth.entity.AuditLog;
import com.minh.ticket_booking.auth.repository.AuditLogRepository;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;
import java.util.concurrent.Executor;

@Slf4j
@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final Executor taskExecutor;

    public AuditLogService(AuditLogRepository auditLogRepository,
                           @Qualifier("taskExecutor") Executor taskExecutor) {
        this.auditLogRepository = auditLogRepository;
        this.taskExecutor = taskExecutor;
    }

    public void log(UUID userId, String action, String details, String ipAddress) {
        Runnable task = () -> {
            try {
                AuditLog auditLog = AuditLog.builder()
                        .userId(userId).action(action)
                        .details(details).ipAddress(ipAddress).build();
                auditLogRepository.save(auditLog);
            } catch (Exception e) {
                log.error("Failed to save audit log: {}", e.getMessage());
            }
        };
        executeAfterCommitOrNow(task);
    }

    public void logCurrentUser(String action, String details, String ipAddress) {
        UUID userId = getCurrentUserId();
        log(userId, action, details, ipAddress);
    }

    public void logWithResource(UUID userId, String action, String resourceType,
                                 String resourceId, String details, String ipAddress) {
        Runnable task = () -> {
            try {
                AuditLog auditLog = AuditLog.builder()
                        .userId(userId).action(action)
                        .resourceType(resourceType).resourceId(resourceId)
                        .details(details).ipAddress(ipAddress).build();
                auditLogRepository.save(auditLog);
            } catch (Exception e) {
                log.error("Failed to save audit log: {}", e.getMessage());
            }
        };
        executeAfterCommitOrNow(task);
    }

    /**
     * If inside a transaction, defers the task to run async AFTER the transaction commits.
     * Otherwise, runs it async immediately.
     */
    private void executeAfterCommitOrNow(Runnable task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    taskExecutor.execute(task);
                }
            });
        } else {
            taskExecutor.execute(task);
        }
    }

    public Page<SecurityEventResponse> getSecurityEvents(UUID userId, Pageable pageable) {
        Page<AuditLog> auditLogs = auditLogRepository.findByUserId(userId, pageable);
        return auditLogs.map(auditLog -> SecurityEventResponse.builder()
                .id(auditLog.getId().toString())
                .action(auditLog.getAction())
                .description(auditLog.getDetails())
                .ipAddress(auditLog.getIpAddress())
                .success(auditLog.isSuccess())
                .createdAt(auditLog.getCreatedAt())
                .build());
    }

    private UUID getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof UserPrincipal) {
            return ((UserPrincipal) authentication.getPrincipal()).getId();
        }
        return null;
    }
}
