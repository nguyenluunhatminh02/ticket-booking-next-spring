package com.minh.ticket_booking.booking.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RevenueAnalyticsResponse {

    // Per-event analytics
    private String eventId;
    private String eventName;
    private String category;
    private String status;
    private long totalTickets;
    private long ticketsSold;
    private long checkIns;
    private BigDecimal totalRevenue;
    private double occupancyRate;
    private List<TierBreakdown> tierBreakdown;

    // Category-level analytics 
    private List<CategoryStats> categoryStats;
    private List<MonthlyRevenue> monthlyRevenue;
    private BigDecimal overallRevenue;

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TierBreakdown {
        private String tierName;
        private long totalQuantity;
        private long soldQuantity;
        private BigDecimal revenue;
        private BigDecimal price;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CategoryStats {
        private String category;
        private long eventCount;
        private long ticketsSold;
        private BigDecimal revenue;
        private double averageOccupancy;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class MonthlyRevenue {
        private String month;
        private BigDecimal revenue;
        private long ticketsSold;
        private long eventCount;
    }
}
