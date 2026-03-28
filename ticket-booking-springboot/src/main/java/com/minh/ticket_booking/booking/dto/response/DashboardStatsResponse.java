package com.minh.ticket_booking.booking.dto.response;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DashboardStatsResponse {
    private long totalEvents;
    private long onSaleEvents;
    private long soldOutEvents;
    private long totalReservations;
    private long confirmedReservations;
    private long totalPayments;
    private BigDecimal totalRevenue;
    private long totalTicketsSold;
    private long totalCheckIns;
    private double averageOccupancyRate;
    private List<TopSellingEvent> topSellingEvents;
    private List<RevenueByDay> revenueByDay;

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TopSellingEvent {
        private String eventName;
        private long ticketsSold;
        private BigDecimal revenue;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class RevenueByDay {
        private String date;
        private BigDecimal revenue;
        private long ticketsSold;
    }
}
