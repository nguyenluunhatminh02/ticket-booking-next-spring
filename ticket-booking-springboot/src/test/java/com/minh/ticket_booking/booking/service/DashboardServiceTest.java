package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.booking.dto.response.DashboardStatsResponse;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.sql.Date;
import java.util.*;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock private EventRepository eventRepository;
    @Mock private ReservationRepository reservationRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private TicketRepository ticketRepository;
    @Mock private CheckInRepository checkInRepository;
    @InjectMocks private DashboardService dashboardService;

    @Nested
    @DisplayName("Get Dashboard Stats")
    class GetDashboardStats {

        @Test
        @DisplayName("should return comprehensive stats using SQL aggregations")
        void shouldReturnStats() {
            when(eventRepository.count()).thenReturn(10L);
            when(eventRepository.countByStatus(EventStatus.ON_SALE)).thenReturn(2L);
            when(eventRepository.countByStatus(EventStatus.SOLD_OUT)).thenReturn(1L);
            when(reservationRepository.count()).thenReturn(50L);
            when(reservationRepository.countByStatus(ReservationStatus.CONFIRMED)).thenReturn(25L);
            when(paymentRepository.count()).thenReturn(40L);
            when(paymentRepository.sumAmountByStatus(PaymentStatus.COMPLETED))
                    .thenReturn(BigDecimal.valueOf(500000));
            when(ticketRepository.count()).thenReturn(100L);
            when(checkInRepository.count()).thenReturn(30L);
            when(eventRepository.calculateAverageOccupancy()).thenReturn(80.0);

            Event topEvent = Event.builder()
                    .totalTickets(100).availableTickets(20).name("Top Event").build();
            when(eventRepository.findTopSellingEvents(any(Pageable.class)))
                    .thenReturn(List.of(topEvent));

            Object[] revenueRow = new Object[]{Date.valueOf("2026-01-15"), BigDecimal.valueOf(500000), 5L};
            List<Object[]> revenueData = new ArrayList<>();
            revenueData.add(revenueRow);
            when(paymentRepository.findRevenueByDay()).thenReturn(revenueData);

            DashboardStatsResponse result = dashboardService.getDashboardStats();

            assertThat(result.getTotalEvents()).isEqualTo(10);
            assertThat(result.getOnSaleEvents()).isEqualTo(2);
            assertThat(result.getSoldOutEvents()).isEqualTo(1);
            assertThat(result.getTotalReservations()).isEqualTo(50);
            assertThat(result.getConfirmedReservations()).isEqualTo(25);
            assertThat(result.getTotalPayments()).isEqualTo(40);
            assertThat(result.getTotalRevenue()).isEqualByComparingTo(BigDecimal.valueOf(500000));
            assertThat(result.getTotalTicketsSold()).isEqualTo(100);
            assertThat(result.getTotalCheckIns()).isEqualTo(30);
            assertThat(result.getAverageOccupancyRate()).isEqualTo(80.0);
            assertThat(result.getTopSellingEvents()).hasSize(1);
            assertThat(result.getTopSellingEvents().getFirst().getEventName()).isEqualTo("Top Event");
            assertThat(result.getRevenueByDay()).hasSize(1);
            assertThat(result.getRevenueByDay().getFirst().getDate()).isEqualTo("2026-01-15");
        }

        @Test
        @DisplayName("should handle empty data with SQL aggregations")
        void shouldHandleEmptyData() {
            when(eventRepository.count()).thenReturn(0L);
            when(eventRepository.countByStatus(any())).thenReturn(0L);
            when(reservationRepository.count()).thenReturn(0L);
            when(reservationRepository.countByStatus(any())).thenReturn(0L);
            when(paymentRepository.count()).thenReturn(0L);
            when(paymentRepository.sumAmountByStatus(any())).thenReturn(BigDecimal.ZERO);
            when(ticketRepository.count()).thenReturn(0L);
            when(checkInRepository.count()).thenReturn(0L);
            when(eventRepository.calculateAverageOccupancy()).thenReturn(0.0);
            when(eventRepository.findTopSellingEvents(any(Pageable.class)))
                    .thenReturn(Collections.emptyList());
            when(paymentRepository.findRevenueByDay()).thenReturn(Collections.emptyList());

            DashboardStatsResponse result = dashboardService.getDashboardStats();

            assertThat(result.getTotalEvents()).isZero();
            assertThat(result.getTotalRevenue()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(result.getAverageOccupancyRate()).isZero();
            assertThat(result.getTopSellingEvents()).isEmpty();
            assertThat(result.getRevenueByDay()).isEmpty();
        }

        @Test
        @DisplayName("should use database-level occupancy calculation")
        void shouldCalculateOccupancyFromDatabase() {
            when(eventRepository.count()).thenReturn(2L);
            when(eventRepository.countByStatus(any())).thenReturn(0L);
            when(reservationRepository.count()).thenReturn(0L);
            when(reservationRepository.countByStatus(any())).thenReturn(0L);
            when(paymentRepository.count()).thenReturn(0L);
            when(paymentRepository.sumAmountByStatus(any())).thenReturn(BigDecimal.ZERO);
            when(ticketRepository.count()).thenReturn(0L);
            when(checkInRepository.count()).thenReturn(0L);
            // Database returns avg of 100% and 50% = 75%
            when(eventRepository.calculateAverageOccupancy()).thenReturn(75.0);
            when(eventRepository.findTopSellingEvents(any(Pageable.class)))
                    .thenReturn(Collections.emptyList());
            when(paymentRepository.findRevenueByDay()).thenReturn(Collections.emptyList());

            DashboardStatsResponse result = dashboardService.getDashboardStats();

            assertThat(result.getAverageOccupancyRate()).isEqualTo(75.0);
        }

        @Test
        @DisplayName("should use database-level revenue grouping")
        void shouldGroupRevenueByDayFromDatabase() {
            when(eventRepository.count()).thenReturn(1L);
            when(eventRepository.countByStatus(any())).thenReturn(0L);
            when(reservationRepository.count()).thenReturn(0L);
            when(reservationRepository.countByStatus(any())).thenReturn(0L);
            when(paymentRepository.count()).thenReturn(2L);
            when(paymentRepository.sumAmountByStatus(PaymentStatus.COMPLETED))
                    .thenReturn(BigDecimal.valueOf(300000));
            when(ticketRepository.count()).thenReturn(0L);
            when(checkInRepository.count()).thenReturn(0L);
            when(eventRepository.calculateAverageOccupancy()).thenReturn(0.0);
            when(eventRepository.findTopSellingEvents(any(Pageable.class)))
                    .thenReturn(Collections.emptyList());

            // Native query returns grouped results
            Object[] day1 = new Object[]{Date.valueOf("2026-01-15"), BigDecimal.valueOf(200000), 2L};
            Object[] day2 = new Object[]{Date.valueOf("2026-01-14"), BigDecimal.valueOf(100000), 1L};
            List<Object[]> revenueData = new ArrayList<>();
            revenueData.add(day1);
            revenueData.add(day2);
            when(paymentRepository.findRevenueByDay()).thenReturn(revenueData);

            DashboardStatsResponse result = dashboardService.getDashboardStats();

            assertThat(result.getRevenueByDay()).hasSize(2);
            assertThat(result.getRevenueByDay().get(0).getTicketsSold()).isEqualTo(2);
            assertThat(result.getRevenueByDay().get(1).getTicketsSold()).isEqualTo(1);
        }
    }
}
