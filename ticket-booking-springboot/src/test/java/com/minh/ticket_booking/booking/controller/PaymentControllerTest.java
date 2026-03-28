package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.config.properties.SecurityProperties;
import com.minh.ticket_booking.auth.security.*;
import tools.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.InitiatePaymentRequest;
import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.service.PaymentService;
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
import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PaymentController.class)
@AutoConfigureMockMvc(addFilters = false)
class PaymentControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private PaymentService paymentService;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    @MockitoBean private AccessDeniedHandlerImpl accessDeniedHandler;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;
    @MockitoBean private SecurityProperties securityProperties;

    private UUID userId;
    private UUID reservationId;
    private UserPrincipal userPrincipal;
    private PaymentResponse testPayment;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        reservationId = UUID.randomUUID();
        userPrincipal = new UserPrincipal(
                userId, "user@test.com", "pass", "Test", "User",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));

        testPayment = PaymentResponse.builder()
                .id(UUID.randomUUID())
                .reservationId(reservationId)
                .amount(new BigDecimal("100.00"))
                .currency("USD")
                .status(PaymentStatus.PENDING)
                .provider("stripe")
                .clientSecret("pi_test_secret")
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userPrincipal, null, userPrincipal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("POST /api/v1/payments/initiate")
    class InitiatePayment {
        @Test
        void shouldInitiatePayment() throws Exception {
            when(paymentService.initiatePayment(any(UUID.class), any(PaymentProvider.class), any()))
                    .thenReturn(testPayment);

            InitiatePaymentRequest request = InitiatePaymentRequest.builder()
                    .reservationId(reservationId)
                    .provider(PaymentProvider.STRIPE)
                    .build();

            mockMvc.perform(post("/api/v1/payments/initiate")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.clientSecret").value("pi_test_secret"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/payments/status/{reservationId}")
    class GetPaymentStatus {
        @Test
        void shouldReturnPaymentStatus() throws Exception {
            when(paymentService.getPaymentStatus(reservationId, userId))
                    .thenReturn(testPayment);

            mockMvc.perform(get("/api/v1/payments/status/{reservationId}", reservationId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.amount").value(100.00));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/payments/webhook/stripe")
    class StripeWebhook {
        @Test
        void shouldHandleWebhook() throws Exception {
            doNothing().when(paymentService).handleStripeWebhook(anyString(), anyString());

            mockMvc.perform(post("/api/v1/payments/webhook/stripe")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"type\":\"payment_intent.succeeded\"}")
                            .header("Stripe-Signature", "t=123,v1=abc"))
                    .andExpect(status().isOk());

            verify(paymentService).handleStripeWebhook(anyString(), eq("t=123,v1=abc"));
        }
    }
}
