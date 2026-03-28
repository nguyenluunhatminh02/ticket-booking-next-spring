package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.InitiatePaymentRequest;
import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.service.PaymentService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    // === GET AVAILABLE PAYMENT PROVIDERS ===

    @GetMapping("/providers")
    public ResponseEntity<List<Map<String, Object>>> getProviders() {
        return ResponseEntity.ok(paymentService.getAvailableProviders());
    }

    // === INITIATE PAYMENT ===

    @PostMapping("/initiate")
    public ResponseEntity<PaymentResponse> initiatePayment(
            @Valid @RequestBody InitiatePaymentRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.initiatePayment(
                        request.getReservationId(), request.getProvider(), user));
    }

    // === GET PAYMENT STATUS ===

    @GetMapping("/status/{reservationId}")
    public ResponseEntity<PaymentResponse> getPaymentStatus(
            @PathVariable UUID reservationId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(paymentService.getPaymentStatus(reservationId, principal.getId()));
    }

    // === REFUND PAYMENT ===

    @PostMapping("/refund/{reservationId}")
    public ResponseEntity<PaymentResponse> refundPayment(
            @PathVariable UUID reservationId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(paymentService.refundPayment(reservationId, principal.getId()));
    }

    // === STRIPE WEBHOOK ===

    @PostMapping("/webhook/stripe")
    public ResponseEntity<Void> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader("Stripe-Signature") String sigHeader) {
        paymentService.handleStripeWebhook(payload, sigHeader);
        return ResponseEntity.ok().build();
    }

    // === PAYOS WEBHOOK (server-to-server) ===

    @PostMapping("/webhook/payos")
    public ResponseEntity<Map<String, String>> handlePayosWebhook(@RequestBody String payload) {
        paymentService.handlePayosWebhook(payload);
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    // === PAYPAL WEBHOOK (server-to-server) ===

    @PostMapping("/webhook/paypal")
    public ResponseEntity<Map<String, String>> handlePaypalWebhook(
            @RequestBody String payload,
            @RequestHeader Map<String, String> headers) {
        paymentService.handlePaypalWebhook(payload, headers);
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    // === PAYPAL CALLBACK (user redirect after approval) ===

    @GetMapping("/callback/paypal")
    public void handlePaypalCallback(
            @RequestParam("token") String orderId,
            HttpServletResponse response) throws IOException {
        try {
            PaymentResponse result = paymentService.capturePaypalOrder(orderId);
            response.sendRedirect(frontendUrl + "/payments/callback?provider=paypal&status="
                    + result.getStatus() + "&reservationId=" + result.getReservationId());
        } catch (Exception e) {
            String errorMsg = e.getMessage() != null ? e.getMessage() : "Payment failed";
            response.sendRedirect(frontendUrl + "/payments/callback?provider=paypal&status=FAILED&error="
                    + java.net.URLEncoder.encode(errorMsg, "UTF-8"));
        }
    }

    // === PAYOS CALLBACK (user redirect after payment) ===

    @GetMapping("/callback/payos")
    public void handlePayosCallback(
            @RequestParam("orderCode") String orderCode,
            @RequestParam("status") String status,
            HttpServletResponse response) throws IOException {
        try {
            PaymentResponse result = paymentService.handlePayosCallback(orderCode, status);
            response.sendRedirect(frontendUrl + "/payments/callback?provider=payos&status="
                    + result.getStatus() + "&reservationId=" + result.getReservationId());
        } catch (Exception e) {
            String errorMsg = e.getMessage() != null ? e.getMessage() : "Payment failed";
            response.sendRedirect(frontendUrl + "/payments/callback?provider=payos&status=FAILED&error="
                    + java.net.URLEncoder.encode(errorMsg, "UTF-8"));
        }
    }

    // === STRIPE CONFIRM (frontend calls after successful payment) ===

    @PostMapping("/confirm-stripe")
    public ResponseEntity<PaymentResponse> confirmStripePayment(
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserPrincipal principal) {
        String paymentIntentId = body.get("paymentIntentId");
        String reservationId = body.get("reservationId");
        if (paymentIntentId == null || paymentIntentId.isBlank()
                || reservationId == null || reservationId.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(paymentService.confirmStripePayment(
                paymentIntentId, UUID.fromString(reservationId), principal.getId()));
    }
}
