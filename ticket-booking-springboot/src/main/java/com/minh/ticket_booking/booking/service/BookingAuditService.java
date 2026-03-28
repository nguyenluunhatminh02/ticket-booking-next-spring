package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.booking.entity.BookingAuditLog;
import com.minh.ticket_booking.booking.repository.BookingAuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingAuditService {

    private final BookingAuditLogRepository auditLogRepository;

    @Async
    public void logAction(User user, String action, String resourceType, UUID resourceId,
                          String details, Map<String, Object> detailsJson, boolean success) {
        try {
            BookingAuditLog logEntry = BookingAuditLog.builder()
                    .user(user)
                    .action(action)
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .details(details)
                    .detailsJson(detailsJson)
                    .success(success)
                    .build();
            auditLogRepository.save(logEntry);
        } catch (Exception e) {
            log.error("Failed to save booking audit log: {}", e.getMessage());
        }
    }

    public void logReservation(User user, UUID reservationId, String action, String details) {
        logAction(user, action, "RESERVATION", reservationId, details, null, true);
    }

    public void logPayment(User user, UUID paymentId, String action, String details) {
        logAction(user, action, "PAYMENT", paymentId, details, null, true);
    }

    public void logEvent(User user, UUID eventId, String action, String details) {
        logAction(user, action, "EVENT", eventId, details, null, true);
    }
}
