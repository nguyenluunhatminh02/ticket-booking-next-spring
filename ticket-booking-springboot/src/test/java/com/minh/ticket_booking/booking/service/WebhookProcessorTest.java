package com.minh.ticket_booking.booking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.booking.config.PayosProperties;
import com.minh.ticket_booking.booking.config.PaypalProperties;
import com.minh.ticket_booking.booking.config.StripeProperties;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.repository.PaymentRepository;
import com.minh.ticket_booking.booking.service.payment.PostPaymentService;
import com.minh.ticket_booking.booking.service.payment.WebhookProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebhookProcessorTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private PostPaymentService postPaymentService;

    private StripeProperties stripeProperties;
    private PayosProperties payosProperties;
    private PaypalProperties paypalProperties;
    private ObjectMapper objectMapper;

    private WebhookProcessor webhookProcessor;

    private static final String PAYOS_CHECKSUM_KEY = "test-checksum-key-abc123";

    @BeforeEach
    void setUp() {
        stripeProperties = new StripeProperties();
        stripeProperties.setWebhookSecret("whsec_test");

        payosProperties = new PayosProperties();
        payosProperties.setChecksumKey(PAYOS_CHECKSUM_KEY);
        payosProperties.setClientId("test-client-id");
        payosProperties.setApiKey("test-api-key");

        paypalProperties = new PaypalProperties();
        paypalProperties.setMode("sandbox");
        paypalProperties.setClientId("test-client");
        paypalProperties.setClientSecret("test-secret");
        // No webhookId set = dev mode (skips verification)

        objectMapper = new ObjectMapper();

        webhookProcessor = new WebhookProcessor(
                paymentRepository, postPaymentService,
                stripeProperties, payosProperties, paypalProperties, objectMapper);
    }

    // ===== HELPER METHODS =====

    private String computeHmacSHA256(String key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKeySpec = new SecretKeySpec(
                    key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(secretKeySpec);
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private Payment createTestPayment(String orderCode) {
        User user = new User();
        user.setId(UUID.randomUUID());

        Reservation reservation = Reservation.builder()
                .id(UUID.randomUUID())
                .user(user)
                .build();

        return Payment.builder()
                .id(UUID.randomUUID())
                .reservation(reservation)
                .user(user)
                .amount(new BigDecimal("50000"))
                .currency("VND")
                .provider("payos")
                .providerPaymentId(orderCode)
                .status(PaymentStatus.PENDING)
                .build();
    }

    /**
     * Build a PayOS webhook payload with valid HMAC_SHA256 signature.
     * Per PayOS docs: signature = HMAC_SHA256(checksumKey, "key1=value1&key2=value2&...")
     * where keys are sorted alphabetically from the data object.
     */
    private String buildPayosWebhookPayload(String orderCode, String rootCode, String dataCode) {
        // Build data fields sorted alphabetically for signature
        TreeMap<String, String> dataFields = new TreeMap<>();
        dataFields.put("accountNumber", "12345678");
        dataFields.put("amount", "50000");
        dataFields.put("code", dataCode);
        dataFields.put("counterAccountBankId", "");
        dataFields.put("counterAccountBankName", "");
        dataFields.put("counterAccountName", "");
        dataFields.put("counterAccountNumber", "");
        dataFields.put("currency", "VND");
        dataFields.put("desc", dataCode.equals("00") ? "Thành công" : "Thất bại");
        dataFields.put("description", "TK" + orderCode);
        dataFields.put("orderCode", orderCode);
        dataFields.put("paymentLinkId", "link123abc");
        dataFields.put("reference", "TF" + orderCode);
        dataFields.put("transactionDateTime", "2025-02-15 12:00:00");
        dataFields.put("virtualAccountName", "");
        dataFields.put("virtualAccountNumber", "");

        StringBuilder sigData = new StringBuilder();
        for (Map.Entry<String, String> entry : dataFields.entrySet()) {
            if (sigData.length() > 0) sigData.append("&");
            sigData.append(entry.getKey()).append("=").append(entry.getValue());
        }

        String signature = computeHmacSHA256(PAYOS_CHECKSUM_KEY, sigData.toString());

        // Build JSON payload
        StringBuilder json = new StringBuilder();
        json.append("{");
        json.append("\"code\":\"").append(rootCode).append("\",");
        json.append("\"desc\":\"success\",");
        json.append("\"success\":true,");
        json.append("\"data\":{");

        boolean first = true;
        for (Map.Entry<String, String> entry : dataFields.entrySet()) {
            if (!first) json.append(",");
            first = false;
            // orderCode and amount are numeric
            if ("orderCode".equals(entry.getKey()) || "amount".equals(entry.getKey())) {
                json.append("\"").append(entry.getKey()).append("\":").append(entry.getValue());
            } else {
                json.append("\"").append(entry.getKey()).append("\":\"").append(entry.getValue()).append("\"");
            }
        }

        json.append("},");
        json.append("\"signature\":\"").append(signature).append("\"");
        json.append("}");

        return json.toString();
    }

    // ===== PAYOS WEBHOOK TESTS =====

    @Nested
    @DisplayName("PayOS Webhook")
    class PayosWebhook {

        @Test
        @DisplayName("Should complete payment on valid signature + code 00")
        void shouldCompletePaymentOnValidPayosWebhook() {
            String orderCode = "123456789";
            Payment payment = createTestPayment(orderCode);
            String payload = buildPayosWebhookPayload(orderCode, "00", "00");

            when(paymentRepository.findByProviderPaymentId(orderCode))
                    .thenReturn(Optional.of(payment));

            webhookProcessor.handlePayosWebhook(payload);

            verify(postPaymentService).completePayment(payment);
        }

        @Test
        @DisplayName("Should fail payment when data.code is not 00")
        void shouldFailPaymentWhenDataCodeNotSuccess() {
            String orderCode = "123456789";
            Payment payment = createTestPayment(orderCode);
            String payload = buildPayosWebhookPayload(orderCode, "00", "01");

            when(paymentRepository.findByProviderPaymentId(orderCode))
                    .thenReturn(Optional.of(payment));

            webhookProcessor.handlePayosWebhook(payload);

            verify(postPaymentService, never()).completePayment(any());
            verify(postPaymentService).publishPaymentFailedEvent(payment);
            assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        }

        @Test
        @DisplayName("Should reject webhook with invalid signature")
        void shouldRejectInvalidSignature() {
            String payload = """
                {
                  "code": "00",
                  "data": {
                    "orderCode": 123456789,
                    "amount": 50000,
                    "code": "00"
                  },
                  "signature": "invalid_signature_here"
                }
                """;

            assertThatThrownBy(() -> webhookProcessor.handlePayosWebhook(payload))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Invalid PayOS webhook signature");
        }

        @Test
        @DisplayName("Should reject webhook with missing signature")
        void shouldRejectMissingSignature() {
            String payload = """
                {
                  "code": "00",
                  "data": {
                    "orderCode": 123456789,
                    "amount": 50000,
                    "code": "00"
                  }
                }
                """;

            assertThatThrownBy(() -> webhookProcessor.handlePayosWebhook(payload))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Invalid PayOS webhook signature");
        }

        @Test
        @DisplayName("Should skip already completed payment (idempotency)")
        void shouldSkipAlreadyCompletedPayment() {
            String orderCode = "123456789";
            Payment payment = createTestPayment(orderCode);
            payment.setStatus(PaymentStatus.COMPLETED);
            String payload = buildPayosWebhookPayload(orderCode, "00", "00");

            when(paymentRepository.findByProviderPaymentId(orderCode))
                    .thenReturn(Optional.of(payment));

            webhookProcessor.handlePayosWebhook(payload);

            verify(postPaymentService, never()).completePayment(any());
        }

        @Test
        @DisplayName("Should handle missing data field gracefully")
        void shouldHandleMissingDataField() {
            String payload = """
                {
                  "code": "00",
                  "signature": "abc123"
                }
                """;

            // Should not throw, just log warning and return
            webhookProcessor.handlePayosWebhook(payload);

            verify(postPaymentService, never()).completePayment(any());
        }

        @Test
        @DisplayName("Should allow webhook when checksumKey not configured (dev mode)")
        void shouldAllowWhenChecksumKeyNotConfigured() {
            payosProperties.setChecksumKey(""); // Simulates dev mode

            String orderCode = "123456789";
            Payment payment = createTestPayment(orderCode);

            // Valid-looking payload but with any signature
            String payload = """
                {
                  "code": "00",
                  "data": {
                    "orderCode": %s,
                    "amount": 50000,
                    "code": "00"
                  },
                  "signature": "any_signature"
                }
                """.formatted(orderCode);

            when(paymentRepository.findByProviderPaymentId(orderCode))
                    .thenReturn(Optional.of(payment));

            webhookProcessor.handlePayosWebhook(payload);

            verify(postPaymentService).completePayment(payment);
        }

        @Test
        @DisplayName("Should log warning when orderCode not found in DB")
        void shouldHandleUnknownOrderCode() {
            String orderCode = "999999999";
            String payload = buildPayosWebhookPayload(orderCode, "00", "00");

            when(paymentRepository.findByProviderPaymentId(orderCode))
                    .thenReturn(Optional.empty());

            // Should not throw
            webhookProcessor.handlePayosWebhook(payload);

            verify(postPaymentService, never()).completePayment(any());
        }
    }

    // ===== PAYPAL WEBHOOK TESTS =====

    @Nested
    @DisplayName("PayPal Webhook")
    class PaypalWebhook {

        @Test
        @DisplayName("Should process PAYMENT.CAPTURE.COMPLETED (dev mode, no webhookId)")
        void shouldProcessPaypalCaptureCompleted() {
            String orderId = "PAYPAL-ORDER-123";
            Payment payment = createTestPayment(orderId);
            payment.setProvider("paypal");

            String payload = """
                {
                  "event_type": "PAYMENT.CAPTURE.COMPLETED",
                  "resource": {
                    "id": "%s",
                    "status": "COMPLETED"
                  }
                }
                """.formatted(orderId);

            when(paymentRepository.findByProviderPaymentId(orderId))
                    .thenReturn(Optional.of(payment));

            webhookProcessor.handlePaypalWebhook(payload, Map.of());

            verify(postPaymentService).completePayment(payment);
        }

        @Test
        @DisplayName("Should resolve orderId from supplementary_data for captures")
        void shouldResolveOrderIdFromSupplementaryData() {
            String orderId = "PAYPAL-ORDER-456";
            Payment payment = createTestPayment(orderId);
            payment.setProvider("paypal");

            String payload = """
                {
                  "event_type": "PAYMENT.CAPTURE.COMPLETED",
                  "resource": {
                    "id": "CAPTURE-789",
                    "supplementary_data": {
                      "related_ids": {
                        "order_id": "%s"
                      }
                    }
                  }
                }
                """.formatted(orderId);

            when(paymentRepository.findByProviderPaymentId(orderId))
                    .thenReturn(Optional.of(payment));

            webhookProcessor.handlePaypalWebhook(payload, Map.of());

            verify(postPaymentService).completePayment(payment);
        }

        @Test
        @DisplayName("Should handle PAYMENT.CAPTURE.DENIED as failure")
        void shouldHandlePaypalCaptureDenied() {
            String orderId = "PAYPAL-ORDER-DENIED";
            Payment payment = createTestPayment(orderId);
            payment.setProvider("paypal");

            String payload = """
                {
                  "event_type": "PAYMENT.CAPTURE.DENIED",
                  "resource": {
                    "id": "%s"
                  }
                }
                """.formatted(orderId);

            when(paymentRepository.findByProviderPaymentId(orderId))
                    .thenReturn(Optional.of(payment));

            webhookProcessor.handlePaypalWebhook(payload, Map.of());

            verify(postPaymentService).publishPaymentFailedEvent(payment);
            assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        }

        @Test
        @DisplayName("Should skip already completed payment (idempotency)")
        void shouldSkipAlreadyCompletedPaypalPayment() {
            String orderId = "PAYPAL-ORDER-DONE";
            Payment payment = createTestPayment(orderId);
            payment.setStatus(PaymentStatus.COMPLETED);
            payment.setProvider("paypal");

            String payload = """
                {
                  "event_type": "PAYMENT.CAPTURE.COMPLETED",
                  "resource": {
                    "id": "%s"
                  }
                }
                """.formatted(orderId);

            when(paymentRepository.findByProviderPaymentId(orderId))
                    .thenReturn(Optional.of(payment));

            webhookProcessor.handlePaypalWebhook(payload, Map.of());

            verify(postPaymentService, never()).completePayment(any());
        }

        @Test
        @DisplayName("Should handle unhandled event types gracefully")
        void shouldIgnoreUnhandledEventTypes() {
            String payload = """
                {
                  "event_type": "INVOICING.INVOICE.CREATED",
                  "resource": {
                    "id": "INV-123"
                  }
                }
                """;

            webhookProcessor.handlePaypalWebhook(payload, Map.of());

            verify(postPaymentService, never()).completePayment(any());
            verify(postPaymentService, never()).publishPaymentFailedEvent(any());
        }

        @Test
        @DisplayName("Should handle missing event_type")
        void shouldHandleMissingEventType() {
            String payload = """
                {
                  "resource": {
                    "id": "some-id"
                  }
                }
                """;

            webhookProcessor.handlePaypalWebhook(payload, Map.of());

            verify(postPaymentService, never()).completePayment(any());
        }

        @Test
        @DisplayName("Should reject invalid JSON payload")
        void shouldRejectInvalidPaypalPayload() {
            assertThatThrownBy(() -> webhookProcessor.handlePaypalWebhook("not-json", Map.of()))
                    .isInstanceOf(BookingException.class);
        }
    }

    // ===== PAYOS SIGNATURE VERIFICATION UNIT TESTS =====

    @Nested
    @DisplayName("PayOS Signature Verification")
    class PayosSignatureVerification {

        @Test
        @DisplayName("Signature matches PayOS HMAC_SHA256 spec from official docs")
        void signatureShouldMatchPayosSpec() {
            // Simulate PayOS webhook data per official docs
            // https://payos.vn/docs/tich-hop-webhook/kiem-tra-du-lieu-voi-signature/
            TreeMap<String, String> data = new TreeMap<>();
            data.put("orderCode", "123");
            data.put("amount", "3000");
            data.put("description", "VQRIO123");
            data.put("accountNumber", "12345678");
            data.put("reference", "TF230204212323");
            data.put("transactionDateTime", "2023-02-04 18:25:00");
            data.put("currency", "VND");
            data.put("paymentLinkId", "124c33293c43417ab7879e14c8d9eb18");
            data.put("code", "00");
            data.put("desc", "Thành công");
            data.put("counterAccountBankId", "");
            data.put("counterAccountBankName", "");
            data.put("counterAccountName", "");
            data.put("counterAccountNumber", "");
            data.put("virtualAccountName", "");
            data.put("virtualAccountNumber", "");

            StringBuilder sigData = new StringBuilder();
            for (Map.Entry<String, String> entry : data.entrySet()) {
                if (sigData.length() > 0) sigData.append("&");
                sigData.append(entry.getKey()).append("=").append(entry.getValue());
            }

            String expectedSignature = computeHmacSHA256(PAYOS_CHECKSUM_KEY, sigData.toString());

            // Build the full webhook payload
            String payloadJson = buildPayosWebhookPayloadFromMap(data, "00", expectedSignature);

            // Create payment for orderCode 123
            Payment payment = createTestPayment("123");
            when(paymentRepository.findByProviderPaymentId("123"))
                    .thenReturn(Optional.of(payment));

            // Should not throw - valid signature
            webhookProcessor.handlePayosWebhook(payloadJson);

            verify(postPaymentService).completePayment(payment);
        }

        private String buildPayosWebhookPayloadFromMap(TreeMap<String, String> data,
                                                        String rootCode, String signature) {
            StringBuilder json = new StringBuilder();
            json.append("{\"code\":\"").append(rootCode).append("\",");
            json.append("\"desc\":\"success\",\"success\":true,\"data\":{");

            boolean first = true;
            for (Map.Entry<String, String> entry : data.entrySet()) {
                if (!first) json.append(",");
                first = false;
                if ("orderCode".equals(entry.getKey()) || "amount".equals(entry.getKey())) {
                    json.append("\"").append(entry.getKey()).append("\":").append(entry.getValue());
                } else {
                    json.append("\"").append(entry.getKey()).append("\":\"")
                            .append(entry.getValue()).append("\"");
                }
            }

            json.append("},\"signature\":\"").append(signature).append("\"}");
            return json.toString();
        }
    }
}
