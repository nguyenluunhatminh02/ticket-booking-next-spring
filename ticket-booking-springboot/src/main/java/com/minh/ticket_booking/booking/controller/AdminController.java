package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.response.DashboardStatsResponse;
import com.minh.ticket_booking.booking.dto.response.EventResponse;
import com.minh.ticket_booking.booking.dto.response.ReservationResponse;
import com.minh.ticket_booking.booking.dto.response.RevenueAnalyticsResponse;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.repository.*;
import com.minh.ticket_booking.booking.service.DashboardService;
import com.minh.ticket_booking.booking.service.PdfReportService;
import com.minh.ticket_booking.booking.service.RevenueAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final EventRepository eventRepository;
    private final ReservationRepository reservationRepository;
    private final PaymentRepository paymentRepository;
    private final DashboardService dashboardService;
    private final RevenueAnalyticsService revenueAnalyticsService;
    private final PdfReportService pdfReportService;

    // === DASHBOARD STATS (enhanced) ===

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardStatsResponse> getDashboardStats() {
        return ResponseEntity.ok(dashboardService.getDashboardStats());
    }

    // === ALL EVENTS (admin view with all statuses) ===

    @GetMapping("/events")
    public ResponseEntity<Page<EventResponse>> listAllEvents(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(
                eventRepository.findAll(pageable).map(BookingMapper::toEventResponse));
    }

    // === ALL RESERVATIONS (admin view) ===

    @GetMapping("/reservations")
    public ResponseEntity<Page<ReservationResponse>> listAllReservations(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(
                reservationRepository.findAll(pageable).map(BookingMapper::toReservationResponse));
    }

    // === REVENUE ANALYTICS ===

    @GetMapping("/analytics/event/{eventId}")
    public ResponseEntity<RevenueAnalyticsResponse> getEventAnalytics(@PathVariable UUID eventId) {
        return ResponseEntity.ok(revenueAnalyticsService.getEventAnalytics(eventId));
    }

    @GetMapping("/analytics/categories")
    public ResponseEntity<RevenueAnalyticsResponse> getCategoryAnalytics() {
        return ResponseEntity.ok(revenueAnalyticsService.getCategoryAnalytics());
    }

    // === PDF REPORTS ===

    @GetMapping("/analytics/event/{eventId}/pdf")
    public ResponseEntity<byte[]> downloadEventReport(@PathVariable UUID eventId) {
        RevenueAnalyticsResponse analytics = revenueAnalyticsService.getEventAnalytics(eventId);
        byte[] pdf = pdfReportService.generateEventReport(analytics);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=event-report-" + eventId + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/analytics/report/pdf")
    public ResponseEntity<byte[]> downloadCategoryReport() {
        RevenueAnalyticsResponse analytics = revenueAnalyticsService.getCategoryAnalytics();
        byte[] pdf = pdfReportService.generateCategoryReport(analytics);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=revenue-analytics-report.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
