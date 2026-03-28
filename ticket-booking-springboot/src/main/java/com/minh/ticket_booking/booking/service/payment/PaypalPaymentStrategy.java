package com.minh.ticket_booking.booking.service.payment;

import com.minh.ticket_booking.booking.config.PaypalProperties;
import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import com.minh.ticket_booking.booking.exception.PaymentException;
import com.paypal.core.PayPalEnvironment;
import com.paypal.core.PayPalHttpClient;
import com.paypal.http.HttpResponse;
import com.paypal.orders.*;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaypalPaymentStrategy implements PaymentProviderStrategy {

    private final PaypalProperties paypalProperties;
    private PayPalHttpClient client;

    @PostConstruct
    public void init() {
        if (isAvailable()) {
            PayPalEnvironment environment = "live".equalsIgnoreCase(paypalProperties.getMode())
                    ? new PayPalEnvironment.Live(paypalProperties.getClientId(), paypalProperties.getClientSecret())
                    : new PayPalEnvironment.Sandbox(paypalProperties.getClientId(), paypalProperties.getClientSecret());
            this.client = new PayPalHttpClient(environment);
            log.info("PayPal payment provider initialized (mode={})", paypalProperties.getMode());
        } else {
            log.warn("PayPal credentials not configured — PayPal payments unavailable");
        }
    }

    @Override
    public PaymentProvider getProvider() {
        return PaymentProvider.PAYPAL;
    }

    @Override
    public boolean isAvailable() {
        return paypalProperties.getClientId() != null && !paypalProperties.getClientId().isBlank()
                && paypalProperties.getClientSecret() != null && !paypalProperties.getClientSecret().isBlank();
    }

    @Override
    @CircuitBreaker(name = "paypal")
    @Retry(name = "paypal")
    public Payment createPayment(Reservation reservation, Payment payment) {
        try {
            // Use payment.getAmount() (final amount after coupon discounts), not reservation.getTotalAmount()
            String amount = payment.getAmount().toPlainString();
            String currency = reservation.getCurrency().toUpperCase();
            String reservationId = reservation.getId().toString();

            OrderRequest orderRequest = new OrderRequest();
            orderRequest.checkoutPaymentIntent("CAPTURE");

            // Application context for redirect URLs
            ApplicationContext appContext = new ApplicationContext()
                    .brandName("Ticket Booking")
                    .landingPage("BILLING")
                    .userAction("PAY_NOW")
                    .returnUrl(paypalProperties.getReturnUrl() + "?reservationId=" + reservationId)
                    .cancelUrl(paypalProperties.getCancelUrl() + "/" + reservationId);
            orderRequest.applicationContext(appContext);

            // Purchase unit
            PurchaseUnitRequest purchaseUnit = new PurchaseUnitRequest()
                    .referenceId(reservationId)
                    .description("Ticket Booking - " + reservation.getEvent().getName())
                    .amountWithBreakdown(new AmountWithBreakdown()
                            .currencyCode(currency)
                            .value(amount));
            orderRequest.purchaseUnits(List.of(purchaseUnit));

            OrdersCreateRequest request = new OrdersCreateRequest().requestBody(orderRequest);
            HttpResponse<Order> response = client.execute(request);
            Order order = response.result();

            // Find approval URL
            String approvalUrl = order.links().stream()
                    .filter(link -> "approve".equals(link.rel()))
                    .findFirst()
                    .map(LinkDescription::href)
                    .orElseThrow(() -> PaymentException.paypalError("No approval URL returned"));

            payment.setProviderPaymentId(order.id());
            payment.setProviderClientSecret(approvalUrl); // Store approval URL
            return payment;

        } catch (IOException e) {
            log.error("PayPal error for reservation {}: {}", reservation.getId(), e.getMessage());
            throw PaymentException.paypalError(e.getMessage());
        }
    }

    @Override
    public PaymentResponse buildResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .reservationId(payment.getReservation().getId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .provider(payment.getProvider())
                .status(payment.getStatus())
                .approvalUrl(payment.getProviderClientSecret()) // approval URL
                .completedAt(payment.getCompletedAt())
                .createdAt(payment.getCreatedAt())
                .build();
    }

    /** Capture a PayPal order after user approves it */
    @CircuitBreaker(name = "paypal")
    @Retry(name = "paypal")
    public Order captureOrder(String orderId) {
        try {
            OrdersCaptureRequest request = new OrdersCaptureRequest(orderId);
            HttpResponse<Order> response = client.execute(request);
            return response.result();
        } catch (IOException e) {
            log.error("PayPal capture error for order {}: {}", orderId, e.getMessage());
            throw PaymentException.paypalError(e.getMessage());
        }
    }
}
