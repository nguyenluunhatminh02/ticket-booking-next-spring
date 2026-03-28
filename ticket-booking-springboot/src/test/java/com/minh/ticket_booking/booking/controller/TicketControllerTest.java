package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.security.*;
import com.minh.ticket_booking.booking.dto.response.TicketResponse;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.service.TicketService;
import com.minh.ticket_booking.booking.service.TotpService;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TicketController.class)
@AutoConfigureMockMvc(addFilters = false)
class TicketControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private TicketService ticketService;
    @MockitoBean private TotpService totpService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private UserPrincipal userPrincipal;
    private TicketResponse sampleTicket;

    @BeforeEach
    void setUp() {
        userPrincipal = new UserPrincipal(
                UUID.randomUUID(), "user@test.com", "pass", "John", "Doe",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userPrincipal, null, userPrincipal.getAuthorities()));

        sampleTicket = TicketResponse.builder()
                .id(UUID.randomUUID())
                .ticketCode("TKT-ABC12345")
                .status(TicketStatus.VALID)
                .tierName("VIP")
                .seatLabel("A-1")
                .price(BigDecimal.valueOf(500000))
                .currency("VND")
                .qrCodeData("TICKET:TKT-ABC12345|EVENT:1|USER:1")
                .issuedAt(Instant.now())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("GET /api/v1/tickets/my")
    class GetMyTickets {
        @Test
        void shouldReturnMyTickets() throws Exception {
            when(ticketService.getMyTickets(eq(userPrincipal.getId()), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(sampleTicket)));

            mockMvc.perform(get("/api/v1/tickets/my"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].ticketCode").value("TKT-ABC12345"))
                    .andExpect(jsonPath("$.content[0].status").value("VALID"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/tickets/{ticketCode}")
    class GetTicketByCode {
        @Test
        void shouldReturnTicket() throws Exception {
            when(ticketService.getTicketByCode(eq("TKT-ABC12345"), eq(userPrincipal.getId()))).thenReturn(sampleTicket);

            mockMvc.perform(get("/api/v1/tickets/TKT-ABC12345"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ticketCode").value("TKT-ABC12345"))
                    .andExpect(jsonPath("$.tierName").value("VIP"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/tickets/{ticketCode}/qr")
    class GetTicketQrCode {
        @Test
        void shouldReturnQrImage() throws Exception {
            when(ticketService.getTicketByCode(eq("TKT-ABC12345"), eq(userPrincipal.getId()))).thenReturn(sampleTicket);
            when(ticketService.generateQrCodeImage(anyString(), eq(300), eq(300)))
                    .thenReturn(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47});

            mockMvc.perform(get("/api/v1/tickets/TKT-ABC12345/qr"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.IMAGE_PNG));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/tickets/{ticketCode}/cancel")
    class CancelTicket {
        @Test
        void shouldCancelTicket() throws Exception {
            TicketResponse cancelled = TicketResponse.builder()
                    .ticketCode("TKT-ABC12345").status(TicketStatus.CANCELLED).build();
            when(ticketService.cancelTicket("TKT-ABC12345", userPrincipal.getId()))
                    .thenReturn(cancelled);

            mockMvc.perform(post("/api/v1/tickets/TKT-ABC12345/cancel"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/tickets/event/{eventId}")
    class GetTicketsByEvent {
        @Test
        void shouldReturnTicketsForAdmin() throws Exception {
            // Re-authenticate as admin
            UserPrincipal admin = new UserPrincipal(
                    UUID.randomUUID(), "admin@test.com", "pass", "Admin", "User",
                    true, true, true, false,
                    List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));

            UUID eventId = UUID.randomUUID();
            when(ticketService.getTicketsByEvent(eq(eventId), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(sampleTicket)));

            mockMvc.perform(get("/api/v1/tickets/event/" + eventId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isArray());
        }
    }
}
