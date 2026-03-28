package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.booking.dto.response.DashboardStatsResponse;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final EventRepository eventRepository;
    private final ReservationRepository reservationRepository;
    private final PaymentRepository paymentRepository;
    private final TicketRepository ticketRepository;
    private final CheckInRepository checkInRepository;

    @Cacheable(value = "dashboardStats", key = "'global'")
    @Transactional(readOnly = true)
    public DashboardStatsResponse getDashboardStats() {
        // Use COUNT queries instead of loading entire tables
        long totalEvents = eventRepository.count();
        long onSaleEvents = eventRepository.countByStatus(EventStatus.ON_SALE);
        long soldOutEvents = eventRepository.countByStatus(EventStatus.SOLD_OUT);
        long totalReservations = reservationRepository.count();
        long confirmedReservations = reservationRepository.countByStatus(ReservationStatus.CONFIRMED);
        long totalPayments = paymentRepository.count();

        // Revenue: SQL SUM instead of loading all payments into memory
        BigDecimal totalRevenue = paymentRepository.sumAmountByStatus(PaymentStatus.COMPLETED);

        long totalTicketsSold = ticketRepository.count();
        long totalCheckIns = checkInRepository.count();

        // Average occupancy: single SQL query instead of loading all events
        double avgOccupancy = calculateAverageOccupancy();

        // Top selling events: SQL ORDER BY + LIMIT instead of loading all events
        List<DashboardStatsResponse.TopSellingEvent> topSelling = getTopSellingEvents();

        // Revenue by day: native SQL GROUP BY instead of loading all payments
        List<DashboardStatsResponse.RevenueByDay> revenueByDay = getRevenueByDay();

        return DashboardStatsResponse.builder()
                .totalEvents(totalEvents)
                .onSaleEvents(onSaleEvents)
                .soldOutEvents(soldOutEvents)
                .totalReservations(totalReservations)
                .confirmedReservations(confirmedReservations)
                .totalPayments(totalPayments)
                .totalRevenue(totalRevenue)
                .totalTicketsSold(totalTicketsSold)
                .totalCheckIns(totalCheckIns)
                .averageOccupancyRate(avgOccupancy)
                .topSellingEvents(topSelling)
                .revenueByDay(revenueByDay)
                .build();
    }

    private double calculateAverageOccupancy() {
        try {
            double rate = eventRepository.calculateAverageOccupancy();
            return BigDecimal.valueOf(rate).setScale(1, RoundingMode.HALF_UP).doubleValue();
        } catch (Exception e) {
            log.warn("Failed to calculate occupancy, returning 0", e);
            return 0.0;
        }
    }

    private List<DashboardStatsResponse.TopSellingEvent> getTopSellingEvents() {
        var events = eventRepository.findTopSellingEvents(PageRequest.of(0, 10));
        return events.stream()
                .map(e -> {
                    int available = e.getAvailableTickets() != null ? e.getAvailableTickets() : 0;
                    int total = e.getTotalTickets() != null ? e.getTotalTickets() : 0;
                    int sold = total - available;
                    return DashboardStatsResponse.TopSellingEvent.builder()
                            .eventName(e.getName())
                            .ticketsSold(sold)
                            .revenue(BigDecimal.ZERO)
                            .build();
                })
                .collect(Collectors.toList());
    }

    private List<DashboardStatsResponse.RevenueByDay> getRevenueByDay() {
        return paymentRepository.findRevenueByDay().stream()
                .filter(row -> row != null && row.length >= 3 && row[0] != null && row[1] != null && row[2] != null)
                .map(row -> DashboardStatsResponse.RevenueByDay.builder()
                        .date(row[0].toString())
                        .revenue(row[1] instanceof BigDecimal bd ? bd : new BigDecimal(row[1].toString()))
                        .ticketsSold(((Number) row[2]).intValue())
                        .build())
                .collect(Collectors.toList());
    }
}
