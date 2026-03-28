package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.request.CheckInRequest;
import com.minh.ticket_booking.booking.dto.response.CheckInResponse;
import com.minh.ticket_booking.booking.entity.CheckIn;
import com.minh.ticket_booking.booking.entity.Ticket;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.repository.CheckInRepository;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import com.minh.ticket_booking.booking.event.EventProducer;
import com.minh.ticket_booking.booking.event.KafkaEvents;
import com.minh.ticket_booking.booking.service.checkin.CheckInValidationChain;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CheckInService {

    private final CheckInRepository checkInRepository;
    private final TicketRepository ticketRepository;
    private final EventProducer eventProducer;
    private final CheckInValidationChain validationChain;
    private final TotpService totpService;

    @Transactional
    public CheckInResponse checkIn(CheckInRequest request, User checkedInBy) {
        String inputCode = request.getTicketCode();
        Ticket ticket = null;

        // Try to parse as TOTP dynamic QR code first
        TotpService.TotpQrData totpData = totpService.parseQrData(inputCode);
        if (totpData != null) {
            // Dynamic QR: extract ticket code and verify TOTP
            ticket = ticketRepository.findByTicketCode(totpData.ticketCode()).orElse(null);

            if (ticket != null && ticket.getQrCodeData() != null) {
                // Verify TOTP code using ticket's stored secret
                String secret = extractTotpSecret(ticket.getQrCodeData());
                if (secret != null && !totpService.verifyCode(secret, totpData.totpCode())) {
                    log.warn("TOTP verification failed for ticket {}", totpData.ticketCode());
                    return CheckInResponse.builder()
                            .successful(false)
                            .failureReason("Invalid or expired dynamic QR code. Please refresh and scan again.")
                            .checkedInAt(Instant.now())
                            .build();
                }
                log.debug("TOTP verified for ticket {}", totpData.ticketCode());
            }
        } else {
            // Legacy static QR code or ticket code lookup
            ticket = ticketRepository.findByTicketCode(inputCode)
                    .or(() -> ticketRepository.findByQrCodeData(inputCode))
                    .orElse(null);
        }

        CheckIn checkIn = new CheckIn();
        checkIn.setCheckedInBy(checkedInBy);
        checkIn.setCheckInLatitude(request.getLatitude());
        checkIn.setCheckInLongitude(request.getLongitude());
        checkIn.setDeviceInfo(request.getDeviceInfo());
        checkIn.setCheckedInAt(Instant.now());

        if (ticket == null) {
            // Cannot persist CheckIn without ticket/event (NOT NULL constraints)
            // Return a failure response directly without saving
            log.warn("Check-in failed: ticket not found for code={}", request.getTicketCode());
            return CheckInResponse.builder()
                    .successful(false)
                    .failureReason("Ticket not found: " + request.getTicketCode())
                    .checkedInAt(checkIn.getCheckedInAt())
                    .build();
        }

        checkIn.setTicket(ticket);
        checkIn.setEvent(ticket.getEvent());

        // Chain of Responsibility: validate ticket through all validators
        Optional<String> failureReason = validationChain.validate(ticket);
        if (failureReason.isPresent()) {
            checkIn.setSuccessful(false);
            checkIn.setFailureReason(failureReason.get());
            checkInRepository.save(checkIn);
            return BookingMapper.toCheckInResponse(checkIn);
        }

        // Successful check-in
        checkIn.setSuccessful(true);
        checkInRepository.save(checkIn);

        // Update ticket status to USED
        ticket.setStatus(TicketStatus.USED);
        ticket.setUsedAt(Instant.now());
        ticketRepository.save(ticket);

        log.info("Check-in successful: ticket={}, event={}, by={}",
                ticket.getTicketCode(), ticket.getEvent().getId(), checkedInBy.getId());

        // Publish Kafka event
        eventProducer.publishCheckInCompleted(KafkaEvents.CheckInCompletedEvent.builder()
                .checkInId(checkIn.getId())
                .ticketCode(ticket.getTicketCode())
                .eventId(ticket.getEvent().getId())
                .eventName(ticket.getEvent().getName())
                .userId(ticket.getUser().getId())
                .attendeeName(ticket.getUser().getFirstName() + " " + ticket.getUser().getLastName())
                .tierName(ticket.getTier() != null ? ticket.getTier().getName() : null)
                .seatLabel(ticket.getSeat() != null ? ticket.getSeat().getSection() + "-" + ticket.getSeat().getRowName() + ticket.getSeat().getSeatNumber() : null)
                .successful(true)
                .build());

        return BookingMapper.toCheckInResponse(checkIn);
    }

    @Transactional(readOnly = true)
    public Page<CheckInResponse> getCheckInsByEvent(UUID eventId, Pageable pageable) {
        return checkInRepository.findByEventIdOrderByCheckedInAtDesc(eventId, pageable)
                .map(BookingMapper::toCheckInResponse);
    }

    @Transactional(readOnly = true)
    public long getCheckInCount(UUID eventId) {
        return checkInRepository.countByEventIdAndSuccessfulTrue(eventId);
    }

    /**
     * Extract TOTP secret from QR data.
     * Format: TICKET:{code}|EVENT:{eventId}|USER:{userId}|TOTP_SECRET:{secret}
     */
    private String extractTotpSecret(String qrCodeData) {
        if (qrCodeData == null) return null;
        String prefix = "TOTP_SECRET:";
        int idx = qrCodeData.indexOf(prefix);
        if (idx < 0) return null;
        return qrCodeData.substring(idx + prefix.length());
    }
}
