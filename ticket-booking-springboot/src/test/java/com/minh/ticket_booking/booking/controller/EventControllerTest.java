package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.security.*;
import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.CreateEventRequest;
import com.minh.ticket_booking.booking.dto.response.*;
import com.minh.ticket_booking.booking.entity.enums.EventCategory;
import com.minh.ticket_booking.booking.entity.enums.EventStatus;
import com.minh.ticket_booking.booking.service.EventService;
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

@WebMvcTest(EventController.class)
@AutoConfigureMockMvc(addFilters = false)
class EventControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private EventService eventService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private EventResponse testEventResponse;
    private UUID eventId;
    private UserPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        eventId = UUID.randomUUID();
        adminPrincipal = new UserPrincipal(
                UUID.randomUUID(), "admin@test.com", "pass", "Admin", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        testEventResponse = EventResponse.builder()
                .id(eventId)
                .name("Test Concert")
                .category(EventCategory.CONCERT)
                .status(EventStatus.ON_SALE)
                .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                .totalTickets(100)
                .availableTickets(100)
                .maxTicketsPerUser(4)
                .queueEnabled(false)
                .venue(VenueResponse.builder()
                        .id(UUID.randomUUID())
                        .name("Test Venue")
                        .city("HCMC")
                        .build())
                .ticketTiers(List.of(TicketTierResponse.builder()
                        .id(UUID.randomUUID())
                        .name("GA")
                        .price(new BigDecimal("50.00"))
                        .currency("USD")
                        .totalQuantity(100)
                        .availableQuantity(100)
                        .build()))
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(adminPrincipal, null, adminPrincipal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();    }

    @Nested
    @DisplayName("GET /api/v1/events/{eventId}")
    class GetEvent {
        @Test
        void shouldReturnEvent() throws Exception {
            when(eventService.getEvent(eventId)).thenReturn(testEventResponse);

            mockMvc.perform(get("/api/v1/events/{eventId}", eventId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Test Concert"))
                    .andExpect(jsonPath("$.category").value("CONCERT"))
                    .andExpect(jsonPath("$.venue.name").value("Test Venue"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/events/search")
    class SearchEvents {
        @Test
        void shouldSearchEvents() throws Exception {
            org.springframework.data.domain.Page<EventResponse> page =
                    new org.springframework.data.domain.PageImpl<>(List.of(testEventResponse));
            when(eventService.searchEvents(eq("concert"), any())).thenReturn(page);

            mockMvc.perform(get("/api/v1/events/search").param("q", "concert"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].name").value("Test Concert"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/events/{eventId}/seats")
    class GetSeatMap {
        @Test
        void shouldReturnSeatMap() throws Exception {
            SeatMapResponse seatMap = SeatMapResponse.builder()
                    .eventId(eventId)
                    .eventName("Test Concert")
                    .totalSeats(100)
                    .availableSeats(95)
                    .sections(Map.of("GA", List.of()))
                    .build();
            when(eventService.getSeatMap(eventId)).thenReturn(seatMap);

            mockMvc.perform(get("/api/v1/events/{eventId}/seats", eventId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalSeats").value(100))
                    .andExpect(jsonPath("$.availableSeats").value(95));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/events (Admin)")
    class CreateEvent {
        @Test
        void shouldCreateEvent() throws Exception {
            when(eventService.createEvent(any(CreateEventRequest.class), any(User.class)))
                    .thenReturn(testEventResponse);

            CreateEventRequest request = CreateEventRequest.builder()
                    .venueId(UUID.randomUUID())
                    .name("New Concert")
                    .category(EventCategory.CONCERT)
                    .eventDate(Instant.now().plus(60, ChronoUnit.DAYS))
                    .build();

            mockMvc.perform(post("/api/v1/events")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.name").value("Test Concert"));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/events/{eventId}/publish")
    class PublishEvent {
        @Test
        void shouldPublishEvent() throws Exception {
            when(eventService.publishEvent(eventId)).thenReturn(testEventResponse);

            mockMvc.perform(post("/api/v1/events/{eventId}/publish", eventId))
                    .andExpect(status().isOk());
        }
    }
}
