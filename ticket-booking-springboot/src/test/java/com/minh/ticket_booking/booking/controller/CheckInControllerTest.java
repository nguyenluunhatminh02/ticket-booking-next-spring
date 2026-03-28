package com.minh.ticket_booking.booking.controller;

import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.security.*;
import com.minh.ticket_booking.booking.dto.request.CheckInRequest;
import com.minh.ticket_booking.booking.dto.response.CheckInResponse;
import com.minh.ticket_booking.booking.service.CheckInService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CheckInController.class)
@AutoConfigureMockMvc(addFilters = false)
class CheckInControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private CheckInService checkInService;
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
    @DisplayName("POST /api/v1/check-in")
    class CheckIn {
        @Test
        void shouldCheckInSuccessfully() throws Exception {
            CheckInRequest request = new CheckInRequest();
            request.setTicketCode("TKT-ABC12345");

            CheckInResponse response = CheckInResponse.builder()
                    .id(UUID.randomUUID())
                    .successful(true)
                    .ticketCode("TKT-ABC12345")
                    .attendeeName("John Doe")
                    .eventName("Concert")
                    .checkedInAt(Instant.now())
                    .build();
            when(checkInService.checkIn(any(CheckInRequest.class), any())).thenReturn(response);

            mockMvc.perform(post("/api/v1/check-in")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.successful").value(true))
                    .andExpect(jsonPath("$.ticketCode").value("TKT-ABC12345"));
        }

        @Test
        void shouldReturnFailedCheckIn() throws Exception {
            CheckInRequest request = new CheckInRequest();
            request.setTicketCode("INVALID");

            CheckInResponse response = CheckInResponse.builder()
                    .id(UUID.randomUUID())
                    .successful(false)
                    .failureReason("Ticket not found: INVALID")
                    .checkedInAt(Instant.now())
                    .build();
            when(checkInService.checkIn(any(CheckInRequest.class), any())).thenReturn(response);

            mockMvc.perform(post("/api/v1/check-in")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.successful").value(false))
                    .andExpect(jsonPath("$.failureReason").value("Ticket not found: INVALID"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/check-in/event/{eventId}")
    class GetCheckIns {
        @Test
        void shouldReturnCheckInsByEvent() throws Exception {
            UUID eventId = UUID.randomUUID();
            CheckInResponse ci = CheckInResponse.builder()
                    .id(UUID.randomUUID()).successful(true).ticketCode("TKT-1")
                    .checkedInAt(Instant.now()).build();
            when(checkInService.getCheckInsByEvent(eq(eventId), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(ci)));

            mockMvc.perform(get("/api/v1/check-in/event/" + eventId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].successful").value(true));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/check-in/event/{eventId}/count")
    class GetCheckInCount {
        @Test
        void shouldReturnCount() throws Exception {
            UUID eventId = UUID.randomUUID();
            when(checkInService.getCheckInCount(eventId)).thenReturn(42L);

            mockMvc.perform(get("/api/v1/check-in/event/" + eventId + "/count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.checkInCount").value(42));
        }
    }
}
