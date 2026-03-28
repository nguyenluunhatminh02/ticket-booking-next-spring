package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.minh.ticket_booking.auth.security.*;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.response.QueuePositionResponse;
import com.minh.ticket_booking.booking.entity.enums.QueueStatus;
import com.minh.ticket_booking.booking.service.QueueService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(QueueController.class)
@AutoConfigureMockMvc(addFilters = false)
class QueueControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private QueueService queueService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private UUID userId;
    private UUID eventId;
    private UserPrincipal userPrincipal;
    private String queueToken;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        eventId = UUID.randomUUID();
        queueToken = "qt_" + UUID.randomUUID();
        userPrincipal = new UserPrincipal(
                userId, "user@test.com", "pass", "Test", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userPrincipal, null, userPrincipal.getAuthorities()));

        User mockUser = new User();
        mockUser.setId(userId);
        mockUser.setEmail("user@test.com");
        when(userRepository.findById(userId)).thenReturn(Optional.of(mockUser));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("POST /api/v1/queue/join/{eventId}")
    class JoinQueue {
        @Test
        void shouldJoinQueue() throws Exception {
            QueuePositionResponse response = QueuePositionResponse.builder()
                    .queueToken(queueToken)
                    .position(5)
                    .status(QueueStatus.WAITING)
                    .estimatedWaitMinutes(5)
                    .build();
            when(queueService.joinQueue(eq(eventId), any())).thenReturn(response);

            mockMvc.perform(post("/api/v1/queue/join/{eventId}", eventId))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.queueToken").value(queueToken))
                    .andExpect(jsonPath("$.position").value(5))
                    .andExpect(jsonPath("$.status").value("WAITING"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/queue/position/{queueToken}")
    class GetQueuePosition {
        @Test
        void shouldReturnPosition() throws Exception {
            QueuePositionResponse response = QueuePositionResponse.builder()
                    .queueToken(queueToken)
                    .position(3)
                    .status(QueueStatus.WAITING)
                    .estimatedWaitMinutes(3)
                    .build();
            when(queueService.getQueuePosition(queueToken)).thenReturn(response);

            mockMvc.perform(get("/api/v1/queue/position/{queueToken}", queueToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.position").value(3));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/queue/leave/{queueToken}")
    class LeaveQueue {
        @Test
        void shouldLeaveQueue() throws Exception {
            doNothing().when(queueService).leaveQueue(queueToken, userId);

            mockMvc.perform(post("/api/v1/queue/leave/{queueToken}", queueToken))
                    .andExpect(status().isOk());

            verify(queueService).leaveQueue(queueToken, userId);
        }
    }
}
