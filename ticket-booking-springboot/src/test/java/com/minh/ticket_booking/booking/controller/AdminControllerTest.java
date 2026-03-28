package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.security.*;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.response.DashboardStatsResponse;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.Venue;
import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.repository.PaymentRepository;
import com.minh.ticket_booking.booking.repository.ReservationRepository;
import com.minh.ticket_booking.booking.service.DashboardService;
import com.minh.ticket_booking.booking.service.PdfReportService;
import com.minh.ticket_booking.booking.service.RevenueAnalyticsService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private EventRepository eventRepository;
    @MockitoBean private ReservationRepository reservationRepository;
    @MockitoBean private PaymentRepository paymentRepository;
    @MockitoBean private DashboardService dashboardService;
    @MockitoBean private RevenueAnalyticsService revenueAnalyticsService;
    @MockitoBean private PdfReportService pdfReportService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private UserPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        adminPrincipal = new UserPrincipal(
                UUID.randomUUID(), "admin@test.com", "pass", "Admin", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(adminPrincipal, null, adminPrincipal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("GET /api/v1/admin/dashboard")
    class Dashboard {
        @Test
        void shouldReturnDashboardStats() throws Exception {
            DashboardStatsResponse stats = DashboardStatsResponse.builder()
                    .totalEvents(10)
                    .onSaleEvents(5)
                    .soldOutEvents(2)
                    .totalReservations(100)
                    .confirmedReservations(80)
                    .totalPayments(80)
                    .totalRevenue(java.math.BigDecimal.valueOf(50000000))
                    .totalTicketsSold(200)
                    .totalCheckIns(150)
                    .averageOccupancyRate(75.0)
                    .topSellingEvents(java.util.Collections.emptyList())
                    .revenueByDay(java.util.Collections.emptyList())
                    .build();
            when(dashboardService.getDashboardStats()).thenReturn(stats);

            mockMvc.perform(get("/api/v1/admin/dashboard"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalEvents").value(10))
                    .andExpect(jsonPath("$.totalReservations").value(100))
                    .andExpect(jsonPath("$.totalPayments").value(80))
                    .andExpect(jsonPath("$.totalTicketsSold").value(200))
                    .andExpect(jsonPath("$.totalCheckIns").value(150));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/admin/events")
    class AdminEvents {
        @Test
        void shouldReturnPaginatedEvents() throws Exception {
            Venue testVenue = Venue.builder().id(UUID.randomUUID()).name("V").city("C").build();
            Event event = Event.builder()
                    .id(UUID.randomUUID())
                    .name("Test Event")
                    .venue(testVenue)
                    .category(EventCategory.CONCERT)
                    .status(EventStatus.ON_SALE)
                    .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                    .totalTickets(100)
                    .availableTickets(80)
                    .build();

            when(eventRepository.findAll(any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(event)));

            mockMvc.perform(get("/api/v1/admin/events"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].name").value("Test Event"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/admin/reservations")
    class AdminReservations {
        @Test
        void shouldReturnPaginatedReservations() throws Exception {
            when(reservationRepository.findAll(any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            mockMvc.perform(get("/api/v1/admin/reservations"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isArray());
        }
    }
}
