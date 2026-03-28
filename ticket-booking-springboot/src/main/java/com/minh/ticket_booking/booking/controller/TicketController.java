package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.response.TicketResponse;
import com.minh.ticket_booking.booking.service.TicketService;
import com.minh.ticket_booking.booking.service.TotpService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;
    private final TotpService totpService;

    @GetMapping("/my")
    public ResponseEntity<Page<TicketResponse>> getMyTickets(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 20, sort = "issuedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ticketService.getMyTickets(principal.getId(), pageable));
    }

    @GetMapping("/{ticketCode}")
    public ResponseEntity<TicketResponse> getTicketByCode(
            @PathVariable String ticketCode,
            @AuthenticationPrincipal UserPrincipal principal) {
        // Admin can view any ticket; regular users can only view their own
        if (principal.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))) {
            return ResponseEntity.ok(ticketService.getTicketByCode(ticketCode));
        }
        return ResponseEntity.ok(ticketService.getTicketByCode(ticketCode, principal.getId()));
    }

    @GetMapping("/{ticketCode}/qr")
    public ResponseEntity<byte[]> getTicketQrCode(
            @PathVariable String ticketCode,
            @AuthenticationPrincipal UserPrincipal principal) {
        // Verify ownership or admin before generating QR
        TicketResponse ticket;
        if (principal.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))) {
            ticket = ticketService.getTicketByCode(ticketCode);
        } else {
            ticket = ticketService.getTicketByCode(ticketCode, principal.getId());
        }
        byte[] qrImage = ticketService.generateQrCodeImage(ticket.getQrCodeData(), 300, 300);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        headers.setContentLength(qrImage.length);
        return new ResponseEntity<>(qrImage, headers, HttpStatus.OK);
    }

    @PostMapping("/{ticketCode}/cancel")
    public ResponseEntity<TicketResponse> cancelTicket(
            @PathVariable String ticketCode,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ticketService.cancelTicket(ticketCode, principal.getId()));
    }

    // Admin: list tickets by event
    @GetMapping("/event/{eventId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<TicketResponse>> getTicketsByEvent(
            @PathVariable UUID eventId,
            @PageableDefault(size = 20, sort = "issuedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ticketService.getTicketsByEvent(eventId, pageable));
    }

    /**
     * Generate a dynamic TOTP QR code that rotates every 30 seconds.
     * Returns TOTP code + QR image data for the client to render.
     */
    @GetMapping("/{ticketCode}/dynamic-qr")
    public ResponseEntity<Map<String, Object>> getDynamicQr(
            @PathVariable String ticketCode,
            @AuthenticationPrincipal UserPrincipal principal) {
        TicketResponse ticket = ticketService.getTicketByCode(ticketCode, principal.getId());
        String qrData = ticket.getQrCodeData();

        // Extract TOTP secret from stored QR data
        String totpSecret = null;
        if (qrData != null && qrData.contains("TOTP_SECRET:")) {
            totpSecret = qrData.substring(qrData.indexOf("TOTP_SECRET:") + "TOTP_SECRET:".length());
        }

        if (totpSecret == null) {
            // Legacy ticket without TOTP — return static QR data
            return ResponseEntity.ok(Map.of(
                    "qrData", qrData != null ? qrData : ticketCode,
                    "isDynamic", false,
                    "ticketCode", ticketCode
            ));
        }

        // Generate dynamic TOTP QR data
        String dynamicQrData = totpService.generateDynamicQrData(ticketCode, totpSecret);
        int secondsRemaining = totpService.getSecondsRemaining();

        return ResponseEntity.ok(Map.of(
                "qrData", dynamicQrData,
                "isDynamic", true,
                "ticketCode", ticketCode,
                "secondsRemaining", secondsRemaining,
                "refreshInterval", 30
        ));
    }
}
