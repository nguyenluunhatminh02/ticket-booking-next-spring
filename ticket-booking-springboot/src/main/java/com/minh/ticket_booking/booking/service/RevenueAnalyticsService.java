package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.response.RevenueAnalyticsResponse;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RevenueAnalyticsService {

    private final EventRepository eventRepository;
    private final TicketRepository ticketRepository;
    private final PaymentRepository paymentRepository;
    private final CheckInRepository checkInRepository;

    /**
     * Get detailed analytics for a single event
     */
    @Transactional(readOnly = true)
    public RevenueAnalyticsResponse getEventAnalytics(UUID eventId) {
        Event event = eventRepository.findByIdWithDetails(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        int totalTickets = event.getTotalTickets();
        int available = event.getAvailableTickets() != null ? event.getAvailableTickets() : 0;
        long sold = totalTickets - available;
        long checkIns = checkInRepository.countByEventIdAndSuccessfulTrue(eventId);

        // Get tier breakdown
        List<RevenueAnalyticsResponse.TierBreakdown> tierBreakdown = event.getTicketTiers().stream()
                .map(tier -> {
                    long tierSold = tier.getTotalQuantity() - tier.getAvailableQuantity();
                    BigDecimal tierRevenue = tier.getPrice().multiply(BigDecimal.valueOf(tierSold));
                    return RevenueAnalyticsResponse.TierBreakdown.builder()
                            .tierName(tier.getName())
                            .totalQuantity(tier.getTotalQuantity())
                            .soldQuantity(tierSold)
                            .revenue(tierRevenue)
                            .price(tier.getPrice())
                            .build();
                })
                .collect(Collectors.toList());

        BigDecimal totalRevenue = tierBreakdown.stream()
                .map(RevenueAnalyticsResponse.TierBreakdown::getRevenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        double occupancy = totalTickets > 0
                ? BigDecimal.valueOf(sold).divide(BigDecimal.valueOf(totalTickets), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).doubleValue()
                : 0.0;

        return RevenueAnalyticsResponse.builder()
                .eventId(event.getId().toString())
                .eventName(event.getName())
                .category(event.getCategory().name())
                .status(event.getStatus().name())
                .totalTickets(totalTickets)
                .ticketsSold(sold)
                .checkIns(checkIns)
                .totalRevenue(totalRevenue)
                .occupancyRate(occupancy)
                .tierBreakdown(tierBreakdown)
                .build();
    }

    /**
     * Get revenue analytics grouped by event category
     */
    @Cacheable(value = "categoryAnalytics")
    @Transactional(readOnly = true)
    public RevenueAnalyticsResponse getCategoryAnalytics() {
        List<Event> allEvents = eventRepository.findAll();

        Map<String, List<Event>> eventsByCategory = allEvents.stream()
                .collect(Collectors.groupingBy(e -> e.getCategory().name()));

        List<RevenueAnalyticsResponse.CategoryStats> categoryStats = eventsByCategory.entrySet().stream()
                .map(entry -> {
                    String category = entry.getKey();
                    List<Event> events = entry.getValue();

                    long ticketsSold = events.stream()
                            .mapToLong(e -> e.getTotalTickets() - (e.getAvailableTickets() != null ? e.getAvailableTickets() : 0))
                            .sum();

                    BigDecimal revenue = events.stream()
                            .flatMap(e -> e.getTicketTiers().stream())
                            .map(tier -> {
                                long sold = tier.getTotalQuantity() - tier.getAvailableQuantity();
                                return tier.getPrice().multiply(BigDecimal.valueOf(sold));
                            })
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    double avgOccupancy = events.stream()
                            .filter(e -> e.getTotalTickets() > 0)
                            .mapToDouble(e -> {
                                int avail = e.getAvailableTickets() != null ? e.getAvailableTickets() : 0;
                                return (double) (e.getTotalTickets() - avail) / e.getTotalTickets() * 100;
                            })
                            .average()
                            .orElse(0.0);

                    return RevenueAnalyticsResponse.CategoryStats.builder()
                            .category(category)
                            .eventCount(events.size())
                            .ticketsSold(ticketsSold)
                            .revenue(revenue)
                            .averageOccupancy(BigDecimal.valueOf(avgOccupancy)
                                    .setScale(1, RoundingMode.HALF_UP).doubleValue())
                            .build();
                })
                .sorted(Comparator.comparing(RevenueAnalyticsResponse.CategoryStats::getRevenue).reversed())
                .collect(Collectors.toList());

        // Monthly revenue (last 12 months)
        List<RevenueAnalyticsResponse.MonthlyRevenue> monthlyRevenue = getMonthlyRevenue(allEvents);

        BigDecimal overallRevenue = categoryStats.stream()
                .map(RevenueAnalyticsResponse.CategoryStats::getRevenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return RevenueAnalyticsResponse.builder()
                .categoryStats(categoryStats)
                .monthlyRevenue(monthlyRevenue)
                .overallRevenue(overallRevenue)
                .build();
    }

    private List<RevenueAnalyticsResponse.MonthlyRevenue> getMonthlyRevenue(List<Event> allEvents) {
        // Group events by month of event date
        Map<String, List<Event>> eventsByMonth = allEvents.stream()
                .filter(e -> e.getEventDate() != null)
                .collect(Collectors.groupingBy(e -> {
                    var dt = e.getEventDate().atZone(java.time.ZoneOffset.UTC);
                    return String.format("%d-%02d", dt.getYear(), dt.getMonthValue());
                }));

        return eventsByMonth.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    String month = entry.getKey();
                    List<Event> events = entry.getValue();

                    long tickets = events.stream()
                            .mapToLong(e -> e.getTotalTickets() - (e.getAvailableTickets() != null ? e.getAvailableTickets() : 0))
                            .sum();

                    BigDecimal rev = events.stream()
                            .flatMap(e -> e.getTicketTiers().stream())
                            .map(tier -> {
                                long sold = tier.getTotalQuantity() - tier.getAvailableQuantity();
                                return tier.getPrice().multiply(BigDecimal.valueOf(sold));
                            })
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    return RevenueAnalyticsResponse.MonthlyRevenue.builder()
                            .month(month)
                            .revenue(rev)
                            .ticketsSold(tickets)
                            .eventCount(events.size())
                            .build();
                })
                .collect(Collectors.toList());
    }
}
