package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.security.*;
import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.ReserveTicketsRequest;
import com.minh.ticket_booking.booking.dto.response.ReservationResponse;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.service.ReservationService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BookingController.class)
@AutoConfigureMockMvc(addFilters = false)
class BookingControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private ReservationService reservationService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private UUID userId;
    private UUID reservationId;
    private UserPrincipal userPrincipal;
    private ReservationResponse testReservation;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        reservationId = UUID.randomUUID();
        userPrincipal = new UserPrincipal(
                userId, "user@test.com", "pass", "Test", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));

        testReservation = ReservationResponse.builder()
                .id(reservationId)
                .eventName("Test Concert")
                .status(ReservationStatus.PENDING)
                .totalAmount(new BigDecimal("100.00"))
                .currency("USD")
                .ticketCount(2)
                .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                .items(List.of())
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userPrincipal, null, userPrincipal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("POST /api/v1/bookings/reserve")
    class ReserveTickets {
        @Test
        void shouldReserveTickets() throws Exception {
            when(reservationService.reserveTickets(any(ReserveTicketsRequest.class), any(User.class)))
                    .thenReturn(testReservation);

            ReserveTicketsRequest request = ReserveTicketsRequest.builder()
                    .eventId(UUID.randomUUID())
                    .tierId(UUID.randomUUID())
                    .quantity(2)
                    .build();

            mockMvc.perform(post("/api/v1/bookings/reserve")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.ticketCount").value(2));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/bookings")
    class GetMyReservations {
        @Test
        void shouldReturnUserReservations() throws Exception {
            when(reservationService.getUserReservations(userId))
                    .thenReturn(List.of(testReservation));

            mockMvc.perform(get("/api/v1/bookings"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].eventName").value("Test Concert"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/bookings/{reservationId}")
    class GetReservation {
        @Test
        void shouldReturnReservation() throws Exception {
            when(reservationService.getReservation(reservationId, userId))
                    .thenReturn(testReservation);

            mockMvc.perform(get("/api/v1/bookings/{reservationId}", reservationId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(reservationId.toString()));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/bookings/{reservationId}/cancel")
    class CancelReservation {
        @Test
        void shouldCancelReservation() throws Exception {
            ReservationResponse cancelled = ReservationResponse.builder()
                    .id(reservationId)
                    .eventName("Test Concert")
                    .status(ReservationStatus.CANCELLED)
                    .totalAmount(new BigDecimal("100.00"))
                    .currency("USD")
                    .ticketCount(2)
                    .items(List.of())
                    .build();
            when(reservationService.cancelReservation(reservationId, userId))
                    .thenReturn(cancelled);

            mockMvc.perform(post("/api/v1/bookings/{reservationId}/cancel", reservationId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
        }
    }
}
