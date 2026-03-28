package com.minh.ticket_booking.booking.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.service.EmailService;
import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.response.TicketResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketRepository ticketRepository;
    private final EmailService emailService;
    private final TotpService totpService;

    /**
     * Issue tickets for a confirmed reservation.
     * Called after payment is confirmed.
     */
    @Transactional
    public List<Ticket> issueTicketsForReservation(Reservation reservation) {
        List<Ticket> tickets = new ArrayList<>();
        User user = reservation.getUser();
        Event event = reservation.getEvent();

        if (reservation.getItems() == null || reservation.getItems().isEmpty()) {
            log.warn("No reservation items for reservation: {}", reservation.getId());
            return tickets;
        }

        for (ReservationItem item : reservation.getItems()) {
            Ticket ticket = new Ticket();
            ticket.setTicketCode(generateTicketCode());
            ticket.setReservation(reservation);
            ticket.setUser(user);
            ticket.setEvent(event);
            ticket.setTier(item.getTier());
            ticket.setSeat(item.getSeat());
            ticket.setStatus(TicketStatus.VALID);
            ticket.setTierName(item.getTier() != null ? item.getTier().getName() : "General");
            ticket.setSeatLabel(item.getSeat() != null ? item.getSeat().getSeatLabel() : null);
            ticket.setPrice(item.getPriceAtBooking());
            ticket.setCurrency(reservation.getCurrency());
            ticket.setIssuedAt(Instant.now());

            // QR code data: includes TOTP secret for dynamic QR rotation
            String totpSecret = totpService.generateSecret();
            String qrData = "TICKET:" + ticket.getTicketCode() + "|EVENT:" + event.getId()
                    + "|USER:" + user.getId() + "|TOTP_SECRET:" + totpSecret;
            ticket.setQrCodeData(qrData);

            tickets.add(ticketRepository.save(ticket));
        }

        log.info("Issued {} tickets for reservation: {}", tickets.size(), reservation.getId());

        // Send ticket confirmation email asynchronously
        try {
            sendTicketEmail(user, event, tickets);
        } catch (Exception e) {
            log.error("Failed to send ticket email for reservation {}: {}", reservation.getId(), e.getMessage());
            // Don't fail the ticket issuance if email fails
        }

        return tickets;
    }

    @Transactional(readOnly = true)
    public Page<TicketResponse> getMyTickets(UUID userId, Pageable pageable) {
        return ticketRepository.findByUserIdOrderByIssuedAtDesc(userId, pageable)
                .map(BookingMapper::toTicketResponse);
    }

    @Transactional(readOnly = true)
    public TicketResponse getTicketByCode(String ticketCode) {
        Ticket ticket = ticketRepository.findByTicketCodeWithDetails(ticketCode)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket", "code", ticketCode));
        return BookingMapper.toTicketResponse(ticket);
    }

    @Transactional(readOnly = true)
    public TicketResponse getTicketByCode(String ticketCode, UUID userId) {
        Ticket ticket = ticketRepository.findByTicketCodeWithDetails(ticketCode)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket", "code", ticketCode));
        if (!ticket.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized to view this ticket", HttpStatus.FORBIDDEN);
        }
        return BookingMapper.toTicketResponse(ticket);
    }

    @Transactional(readOnly = true)
    public Page<TicketResponse> getTicketsByEvent(UUID eventId, Pageable pageable) {
        return ticketRepository.findByEventIdOrderByIssuedAtDesc(eventId, pageable)
                .map(BookingMapper::toTicketResponse);
    }

    @Transactional
    public TicketResponse cancelTicket(String ticketCode, UUID userId) {
        Ticket ticket = ticketRepository.findByTicketCode(ticketCode)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket", "code", ticketCode));

        if (!ticket.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized to cancel this ticket", HttpStatus.FORBIDDEN);
        }
        if (ticket.getStatus() != TicketStatus.VALID) {
            throw new BookingException("Ticket cannot be cancelled. Current status: " + ticket.getStatus(), HttpStatus.BAD_REQUEST);
        }

        ticket.setStatus(TicketStatus.CANCELLED);
        ticket.setCancelledAt(Instant.now());
        ticketRepository.save(ticket);
        log.info("Ticket cancelled: {}", ticketCode);
        return BookingMapper.toTicketResponse(ticket);
    }

    /**
     * Generate QR code as PNG byte array.
     */
    public byte[] generateQrCodeImage(String data, int width, int height) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix bitMatrix = writer.encode(data, BarcodeFormat.QR_CODE, width, height);
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
            return outputStream.toByteArray();
        } catch (WriterException | IOException e) {
            log.error("Failed to generate QR code: {}", e.getMessage());
            throw new RuntimeException("QR code generation failed", e);
        }
    }

    public static String generateTicketCode() {
        // Format: TKT-XXXXXXXX (8 chars uppercase alphanumeric)
        String uuid = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return "TKT-" + uuid;
    }

    private void sendTicketEmail(User user, Event event, List<Ticket> tickets) {
        var ticketDetails = tickets.stream().map(t -> {
            var map = new java.util.HashMap<String, Object>();
            map.put("ticketCode", t.getTicketCode());
            map.put("tierName", t.getTierName());
            map.put("seatLabel", t.getSeatLabel());
            map.put("price", t.getPrice() != null ? t.getPrice().toPlainString() : "0");
            map.put("currency", t.getCurrency() != null ? t.getCurrency() : "USD");
            return map;
        }).toList();

        String eventDateStr = event.getEventDate() != null
                ? java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy 'at' HH:mm")
                        .withZone(java.time.ZoneId.systemDefault())
                        .format(event.getEventDate())
                : "TBA";

        String venueName = event.getVenue() != null ? event.getVenue().getName() : "";

        emailService.sendTicketConfirmationEmail(
                user.getEmail(),
                user.getFirstName() != null ? user.getFirstName() : user.getEmail().split("@")[0],
                Map.of(
                        "eventName", event.getName(),
                        "eventDate", eventDateStr,
                        "venueName", venueName,
                        "tickets", ticketDetails
                )
        );
    }
}
