package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.exception.PaymentException;
import com.minh.ticket_booking.booking.repository.PaymentRepository;
import com.minh.ticket_booking.booking.repository.ReservationRepository;
import com.minh.ticket_booking.booking.service.payment.PaymentCallbackService;
import com.minh.ticket_booking.booking.service.payment.PaymentProviderStrategy;
import com.minh.ticket_booking.booking.service.payment.PaypalPaymentStrategy;
import com.minh.ticket_booking.booking.service.payment.RefundService;
import com.minh.ticket_booking.booking.service.payment.WebhookProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private ReservationRepository reservationRepository;
    @Mock private ReservationService reservationService;
    @Mock private PaypalPaymentStrategy paypalStrategy;
    @Mock private PaymentProviderStrategy stripeStrategy;
    @Mock private WebhookProcessor webhookProcessor;
    @Mock private PaymentCallbackService callbackService;
    @Mock private RefundService refundService;

    private PaymentService paymentService;

    private User testUser;
    private Event testEvent;
    private Reservation testReservation;
    private Venue testVenue;

    @BeforeEach
    void setUp() {
        // Configure mock strategies
        lenient().when(stripeStrategy.getProvider()).thenReturn(PaymentProvider.STRIPE);
        lenient().when(stripeStrategy.isAvailable()).thenReturn(true);
        lenient().when(paypalStrategy.getProvider()).thenReturn(PaymentProvider.PAYPAL);
        lenient().when(paypalStrategy.isAvailable()).thenReturn(true);

        paymentService = new PaymentService(
                paymentRepository, reservationRepository, reservationService,
                List.of(stripeStrategy, paypalStrategy), webhookProcessor, callbackService, refundService);

        testUser = new User();
        testUser.setId(UUID.randomUUID());

        testVenue = Venue.builder()
                .id(UUID.randomUUID())
                .name("Venue")
                .city("HCMC")
                .country("VN")
                .capacity(500)
                .build();

        testEvent = Event.builder()
                .id(UUID.randomUUID())
                .name("Test Event")
                .venue(testVenue)
                .build();

        testReservation = Reservation.builder()
                .id(UUID.randomUUID())
                .user(testUser)
                .event(testEvent)
                .status(ReservationStatus.PENDING)
                .totalAmount(new BigDecimal("100.00"))
                .currency("USD")
                .ticketCount(2)
                .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                .items(new ArrayList<>())
                .build();
    }

    @Nested
    @DisplayName("Initiate Payment")
    class InitiatePayment {

        @Test
        void shouldRejectPaymentForOtherUserReservation() {
            User otherUser = new User();
            otherUser.setId(UUID.randomUUID());
            testReservation.setUser(otherUser);

            when(reservationRepository.findByIdWithDetails(testReservation.getId()))
                    .thenReturn(Optional.of(testReservation));

            assertThatThrownBy(() -> paymentService.initiatePayment(
                    testReservation.getId(), PaymentProvider.STRIPE, testUser))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Not authorized");
        }

        @Test
        void shouldRejectPaymentForConfirmedReservation() {
            testReservation.setStatus(ReservationStatus.CONFIRMED);

            when(reservationRepository.findByIdWithDetails(testReservation.getId()))
                    .thenReturn(Optional.of(testReservation));

            assertThatThrownBy(() -> paymentService.initiatePayment(
                    testReservation.getId(), PaymentProvider.STRIPE, testUser))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("already confirmed");
        }

        @Test
        void shouldReactivateExpiredReservationWhenSeatsAvailable() {
            testReservation.setStatus(ReservationStatus.CANCELLED);
            testReservation.setCancelledAt(Instant.now().minus(5, ChronoUnit.MINUTES));

            PaymentResponse mockResponse = PaymentResponse.builder()
                    .id(UUID.randomUUID())
                    .status(PaymentStatus.PENDING)
                    .clientSecret("pi_secret_reactivated")
                    .build();

            when(reservationRepository.findByIdWithDetails(testReservation.getId()))
                    .thenReturn(Optional.of(testReservation));
            when(reservationService.reactivateReservation(testReservation)).thenReturn(true);
            when(paymentRepository.findByReservationIdAndStatusIn(eq(testReservation.getId()), anyList()))
                    .thenReturn(Collections.emptyList());

            Payment createdPayment = Payment.builder()
                    .id(UUID.randomUUID()).reservation(testReservation).user(testUser)
                    .amount(testReservation.getTotalAmount()).currency("USD")
                    .provider("stripe").status(PaymentStatus.PENDING)
                    .providerClientSecret("pi_secret_reactivated").build();
            when(stripeStrategy.createPayment(eq(testReservation), any())).thenReturn(createdPayment);
            when(paymentRepository.save(any())).thenReturn(createdPayment);
            when(stripeStrategy.buildResponse(createdPayment)).thenReturn(mockResponse);

            PaymentResponse result = paymentService.initiatePayment(
                    testReservation.getId(), PaymentProvider.STRIPE, testUser);

            assertThat(result.getClientSecret()).isEqualTo("pi_secret_reactivated");
            verify(reservationService).reactivateReservation(testReservation);
        }

        @Test
        void shouldRejectExpiredReservationWhenSeatsUnavailable() {
            testReservation.setStatus(ReservationStatus.CANCELLED);

            when(reservationRepository.findByIdWithDetails(testReservation.getId()))
                    .thenReturn(Optional.of(testReservation));
            when(reservationService.reactivateReservation(testReservation)).thenReturn(false);

            assertThatThrownBy(() -> paymentService.initiatePayment(
                    testReservation.getId(), PaymentProvider.STRIPE, testUser))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("no longer available");
        }

        @Test
        void shouldReturnExistingPendingPaymentForSameProvider() {
            Payment existingPayment = Payment.builder()
                    .id(UUID.randomUUID())
                    .reservation(testReservation)
                    .user(testUser)
                    .amount(new BigDecimal("100.00"))
                    .currency("USD")
                    .provider("stripe")
                    .status(PaymentStatus.PENDING)
                    .providerClientSecret("pi_secret_123")
                    .build();

            PaymentResponse mockResponse = PaymentResponse.builder()
                    .id(existingPayment.getId())
                    .status(PaymentStatus.PENDING)
                    .clientSecret("pi_secret_123")
                    .build();

            when(reservationRepository.findByIdWithDetails(testReservation.getId()))
                    .thenReturn(Optional.of(testReservation));
            when(paymentRepository.findByReservationIdAndStatusIn(
                    eq(testReservation.getId()), anyList())).thenReturn(List.of(existingPayment));
            when(stripeStrategy.buildResponse(existingPayment)).thenReturn(mockResponse);

            PaymentResponse result = paymentService.initiatePayment(
                    testReservation.getId(), PaymentProvider.STRIPE, testUser);

            assertThat(result.getStatus()).isEqualTo(PaymentStatus.PENDING);
            verify(paymentRepository, never()).save(any());
        }

        @Test
        void shouldRejectAlreadyPaidReservation() {
            Payment completedPayment = Payment.builder()
                    .id(UUID.randomUUID())
                    .reservation(testReservation)
                    .user(testUser)
                    .amount(new BigDecimal("100.00"))
                    .currency("USD")
                    .provider("stripe")
                    .status(PaymentStatus.COMPLETED)
                    .build();

            when(reservationRepository.findByIdWithDetails(testReservation.getId()))
                    .thenReturn(Optional.of(testReservation));
            when(paymentRepository.findByReservationIdAndStatusIn(
                    eq(testReservation.getId()), anyList())).thenReturn(List.of(completedPayment));

            assertThatThrownBy(() -> paymentService.initiatePayment(
                    testReservation.getId(), PaymentProvider.STRIPE, testUser))
                    .isInstanceOf(PaymentException.class);
        }

        @Test
        void shouldThrowWhenReservationNotFound() {
            UUID id = UUID.randomUUID();
            when(reservationRepository.findByIdWithDetails(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> paymentService.initiatePayment(
                    id, PaymentProvider.STRIPE, testUser))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Get Payment Status")
    class GetPaymentStatus {

        @Test
        void shouldReturnPaymentStatus() {
            Payment payment = Payment.builder()
                    .id(UUID.randomUUID())
                    .reservation(testReservation)
                    .user(testUser)
                    .amount(new BigDecimal("100.00"))
                    .currency("USD")
                    .provider("stripe")
                    .status(PaymentStatus.COMPLETED)
                    .build();

            PaymentResponse mockResponse = PaymentResponse.builder()
                    .id(payment.getId())
                    .status(PaymentStatus.COMPLETED)
                    .build();

            when(paymentRepository.findByReservationId(testReservation.getId()))
                    .thenReturn(Optional.of(payment));
            when(stripeStrategy.buildResponse(payment)).thenReturn(mockResponse);

            PaymentResponse result = paymentService.getPaymentStatus(
                    testReservation.getId(), testUser.getId());

            assertThat(result.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        }

        @Test
        void shouldThrowWhenPaymentNotFound() {
            UUID resId = UUID.randomUUID();
            when(paymentRepository.findByReservationId(resId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> paymentService.getPaymentStatus(resId, testUser.getId()))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Refund Payment")
    class RefundPayment {

        @Test
        void shouldRefundConfirmedReservation() {
            PaymentResponse mockResponse = PaymentResponse.builder()
                    .id(UUID.randomUUID())
                    .status(PaymentStatus.REFUNDED)
                    .build();

            when(refundService.refundPayment(testReservation.getId(), testUser.getId()))
                    .thenReturn(mockResponse);

            PaymentResponse result = paymentService.refundPayment(testReservation.getId(), testUser.getId());

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
            verify(refundService).refundPayment(testReservation.getId(), testUser.getId());
        }

        @Test
        void shouldRejectRefundForNonConfirmedReservation() {
            when(refundService.refundPayment(testReservation.getId(), testUser.getId()))
                    .thenThrow(new BookingException("Only CONFIRMED reservations can be refunded", org.springframework.http.HttpStatus.BAD_REQUEST));

            assertThatThrownBy(() -> paymentService.refundPayment(testReservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("CONFIRMED");
        }

        @Test
        void shouldRejectRefundWhenNoCompletedPayment() {
            when(refundService.refundPayment(testReservation.getId(), testUser.getId()))
                    .thenThrow(new PaymentException("No completed payment found for this reservation", org.springframework.http.HttpStatus.NOT_FOUND));

            assertThatThrownBy(() -> paymentService.refundPayment(testReservation.getId(), testUser.getId()))
                    .isInstanceOf(PaymentException.class)
                    .hasMessageContaining("No completed payment");
        }

        @Test
        void shouldRejectRefundForOtherUserReservation() {
            when(refundService.refundPayment(testReservation.getId(), testUser.getId()))
                    .thenThrow(new BookingException("Not authorized to refund this reservation", org.springframework.http.HttpStatus.FORBIDDEN));

            assertThatThrownBy(() -> paymentService.refundPayment(testReservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Not authorized");
        }
    }
}
