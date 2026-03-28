package com.minh.ticket_booking.booking.service.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minh.ticket_booking.booking.config.PayosProperties;
import com.minh.ticket_booking.booking.config.PaypalProperties;
import com.minh.ticket_booking.booking.config.StripeProperties;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import com.minh.ticket_booking.booking.entity.enums.PaymentStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.repository.PaymentRepository;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.PaymentIntent;
import com.stripe.net.Webhook;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Handles Stripe webhook processing.
 * Extracted from PaymentService (Facade pattern) — single responsibility for webhook events.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookProcessor {

    private final PaymentRepository paymentRepository;
    private final PostPaymentService postPaymentService;
    private final StripeProperties stripeProperties;
    private final PayosProperties payosProperties;
    private final PaypalProperties paypalProperties;
    private final ObjectMapper objectMapper;

    @Transactional
    public void handleStripeWebhook(String payload, String sigHeader) {
        try {
            com.stripe.model.Event event = Webhook.constructEvent(
                    payload, sigHeader, stripeProperties.getWebhookSecret());

            String type = event.getType();
            log.info("Stripe webhook received: {}", type);

            if ("payment_intent.succeeded".equals(type)) {
                handlePaymentSucceeded(event);
            } else if ("payment_intent.payment_failed".equals(type)) {
                handlePaymentFailed(event);
            }

        } catch (SignatureVerificationException e) {
            log.error("Stripe webhook signature verification failed: {}", e.getMessage());
            throw new BookingException("Invalid webhook signature", HttpStatus.BAD_REQUEST);
        }
    }

    private void handlePaymentSucceeded(com.stripe.model.Event event) {
        PaymentIntent intent = (PaymentIntent) event.getDataObjectDeserializer()
                .getObject().orElse(null);
        if (intent == null) return;

        paymentRepository.findByProviderPaymentId(intent.getId()).ifPresent(payment -> {
            postPaymentService.completePayment(payment);
            log.info("Stripe payment succeeded: {} -> reservation confirmed: {}",
                    payment.getId(), payment.getReservation().getId());
        });
    }

    private void handlePaymentFailed(com.stripe.model.Event event) {
        PaymentIntent intent = (PaymentIntent) event.getDataObjectDeserializer()
                .getObject().orElse(null);
        if (intent == null) return;

        paymentRepository.findByProviderPaymentId(intent.getId()).ifPresent(payment -> {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(intent.getLastPaymentError() != null
                    ? intent.getLastPaymentError().getMessage() : "Payment failed");
            paymentRepository.save(payment);
            log.warn("Stripe payment failed: {} for reservation {}",
                    payment.getId(), payment.getReservation().getId());

            postPaymentService.publishPaymentFailedEvent(payment);

            // Auto-release reservation on payment failure so seats become available
            try {
                var reservation = payment.getReservation();
                if (reservation != null && reservation.getStatus() != null) {
                    log.info("Auto-releasing reservation {} due to payment failure", reservation.getId());
                }
            } catch (Exception e) {
                log.error("Failed to release reservation after payment failure: {}", e.getMessage());
            }
        });
    }

    // === PAYOS WEBHOOK ===
    // Ref: https://payos.vn/docs/du-lieu-tra-ve/webhook/
    // Ref: https://payos.vn/docs/tich-hop-webhook/kiem-tra-du-lieu-voi-signature/

    @Transactional
    public void handlePayosWebhook(String payload) {
        try {
            JsonNode root = objectMapper.readTree(payload);
            String rootCode = root.has("code") ? root.get("code").asText() : null;
            String signature = root.has("signature") ? root.get("signature").asText() : null;

            JsonNode data = root.get("data");
            if (data == null) {
                log.warn("PayOS webhook: missing data field");
                return;
            }

            // Verify webhook signature using HMAC_SHA256 (per PayOS docs)
            if (!verifyPayosSignature(data, signature)) {
                log.error("PayOS webhook: signature verification FAILED");
                throw new BookingException("Invalid PayOS webhook signature", HttpStatus.BAD_REQUEST);
            }

            String orderCode = data.has("orderCode") ? data.get("orderCode").asText() : null;
            if (orderCode == null) {
                log.warn("PayOS webhook: missing orderCode in data");
                return;
            }

            // PayOS uses "code" field for status: root code "00" = webhook success,
            // data.code "00" = payment transaction success
            String dataCode = data.has("code") ? data.get("code").asText() : null;
            boolean paymentSuccess = "00".equals(rootCode) && "00".equals(dataCode);

            log.info("PayOS webhook received: orderCode={}, rootCode={}, dataCode={}, success={}",
                    orderCode, rootCode, dataCode, paymentSuccess);

            paymentRepository.findByProviderPaymentId(orderCode).ifPresentOrElse(payment -> {
                if (payment.getStatus() == PaymentStatus.COMPLETED) {
                    log.info("PayOS webhook: payment {} already completed, skipping", payment.getId());
                    return;
                }

                if (paymentSuccess) {
                    postPaymentService.completePayment(payment);
                    log.info("PayOS webhook: payment succeeded for orderCode={}", orderCode);
                } else {
                    payment.setStatus(PaymentStatus.FAILED);
                    payment.setFailureReason("PayOS webhook: rootCode=" + rootCode + ", dataCode=" + dataCode);
                    paymentRepository.save(payment);
                    postPaymentService.publishPaymentFailedEvent(payment);
                    log.warn("PayOS webhook: payment failed for orderCode={}", orderCode);
                }
            }, () -> log.warn("PayOS webhook: no payment found for orderCode={}", orderCode));

        } catch (BookingException e) {
            throw e;
        } catch (Exception e) {
            log.error("PayOS webhook processing error: {}", e.getMessage(), e);
            throw new BookingException("Invalid PayOS webhook payload", HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Verify PayOS webhook signature using HMAC_SHA256.
     * Per PayOS docs: signature = HMAC_SHA256(checksumKey, "key1=value1&key2=value2&...")
     * where keys are sorted alphabetically from the data object.
     * Null/undefined values are treated as empty string "".
     *
     * @see <a href="https://payos.vn/docs/tich-hop-webhook/kiem-tra-du-lieu-voi-signature/">PayOS Signature Docs</a>
     */
    private boolean verifyPayosSignature(JsonNode data, String signature) {
        if (signature == null || signature.isBlank()) {
            log.warn("PayOS webhook: no signature provided");
            return false;
        }

        if (payosProperties.getChecksumKey() == null || payosProperties.getChecksumKey().isBlank()) {
            log.error("PayOS checksumKey not configured — cannot verify webhook signature");
            throw new BookingException("PayOS checksumKey not configured", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        try {
            // Sort data fields alphabetically and create signature data string
            TreeMap<String, String> sortedFields = new TreeMap<>();
            Iterator<Map.Entry<String, JsonNode>> fields = data.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                String value = field.getValue().isNull() ? "" : field.getValue().asText();
                sortedFields.put(field.getKey(), value);
            }

            String dataString = sortedFields.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining("&"));

            String computedSignature = hmacSHA256(payosProperties.getChecksumKey(), dataString);

            boolean valid = computedSignature.equals(signature);
            if (!valid) {
                log.error("PayOS signature mismatch: expected={}, computed={}, dataString={}",
                        signature, computedSignature, dataString);
            }
            return valid;
        } catch (Exception e) {
            log.error("PayOS signature verification error: {}", e.getMessage());
            return false;
        }
    }

    private String hmacSHA256(String key, String data) {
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
            throw new RuntimeException("Failed to compute HMAC-SHA256", e);
        }
    }

    // === PAYPAL WEBHOOK ===
    // Ref: https://developer.paypal.com/docs/api-basics/notifications/webhooks/

    @Transactional
    public void handlePaypalWebhook(String payload, Map<String, String> headers) {
        try {
            // Verify PayPal webhook signature via PayPal's verify-webhook-signature API
            if (!verifyPaypalWebhookSignature(payload, headers)) {
                log.error("PayPal webhook: signature verification FAILED");
                throw new BookingException("Invalid PayPal webhook signature", HttpStatus.BAD_REQUEST);
            }

            JsonNode root = objectMapper.readTree(payload);
            String eventType = root.has("event_type") ? root.get("event_type").asText() : null;

            log.info("PayPal webhook received: event_type={}", eventType);

            if (eventType == null) {
                log.warn("PayPal webhook: missing event_type");
                return;
            }

            JsonNode resource = root.get("resource");
            if (resource == null) {
                log.warn("PayPal webhook: missing resource");
                return;
            }

            String orderId = resource.has("id") ? resource.get("id").asText() : null;

            switch (eventType) {
                case "PAYMENT.CAPTURE.COMPLETED", "CHECKOUT.ORDER.COMPLETED" -> {
                    // For capture events, the order ID may be in supplementary_data
                    String resolvedOrderId = orderId;
                    if (resource.has("supplementary_data")) {
                        JsonNode related = resource.get("supplementary_data")
                                .path("related_ids");
                        if (related.has("order_id")) {
                            resolvedOrderId = related.get("order_id").asText();
                        }
                    }
                    handlePaypalSuccess(resolvedOrderId);
                }
                case "PAYMENT.CAPTURE.DENIED", "PAYMENT.CAPTURE.DECLINED",
                     "CHECKOUT.ORDER.DECLINED" -> {
                    handlePaypalFailure(orderId, eventType);
                }
                default -> log.info("PayPal webhook: unhandled event_type={}", eventType);
            }

        } catch (BookingException e) {
            throw e;
        } catch (Exception e) {
            log.error("PayPal webhook processing error: {}", e.getMessage(), e);
            throw new BookingException("Invalid PayPal webhook payload", HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Verify PayPal webhook signature by calling PayPal's verify-webhook-signature API.
     * Required headers: PAYPAL-TRANSMISSION-ID, PAYPAL-TRANSMISSION-TIME,
     *                    PAYPAL-TRANSMISSION-SIG, PAYPAL-CERT-URL, PAYPAL-AUTH-ALGO
     *
     * @see <a href="https://developer.paypal.com/docs/api/webhooks/v1/#verify-webhook-signature_post">PayPal Docs</a>
     */
    @SuppressWarnings("unchecked")
    private boolean verifyPaypalWebhookSignature(String payload, Map<String, String> headers) {
        String webhookId = paypalProperties.getWebhookId();
        if (webhookId == null || webhookId.isBlank()) {
            log.error("PayPal webhookId not configured — cannot verify webhook signature");
            throw new BookingException("PayPal webhookId not configured", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        // Spring lowercases header names in @RequestHeader Map<String, String>
        String transmissionId = headers.get("paypal-transmission-id");
        String transmissionTime = headers.get("paypal-transmission-time");
        String transmissionSig = headers.get("paypal-transmission-sig");
        String certUrl = headers.get("paypal-cert-url");
        String authAlgo = headers.get("paypal-auth-algo");

        if (transmissionId == null || transmissionSig == null) {
            log.warn("PayPal webhook: missing required transmission headers");
            return false;
        }

        try {
            String baseUrl = "live".equalsIgnoreCase(paypalProperties.getMode())
                    ? "https://api-m.paypal.com"
                    : "https://api-m.sandbox.paypal.com";

            RestTemplate rest = new RestTemplate();
            // Configure timeouts to prevent hanging connections
            org.springframework.http.client.SimpleClientHttpRequestFactory factory =
                    new org.springframework.http.client.SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(5000);  // 5 seconds
            factory.setReadTimeout(10000);    // 10 seconds
            rest.setRequestFactory(factory);

            // Step 1: Get OAuth2 access token
            String tokenUrl = baseUrl + "/v1/oauth2/token";
            HttpHeaders tokenHeaders = new HttpHeaders();
            tokenHeaders.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
            tokenHeaders.setBasicAuth(paypalProperties.getClientId(), paypalProperties.getClientSecret());
            HttpEntity<String> tokenRequest = new HttpEntity<>("grant_type=client_credentials", tokenHeaders);

            Map<String, Object> tokenResponse = rest.postForObject(tokenUrl, tokenRequest, Map.class);
            if (tokenResponse == null || !tokenResponse.containsKey("access_token")) {
                log.error("PayPal OAuth token request failed");
                return false;
            }
            String accessToken = (String) tokenResponse.get("access_token");

            // Step 2: Call verify-webhook-signature API
            String verifyUrl = baseUrl + "/v1/notifications/verify-webhook-signature";

            Map<String, Object> verifyBody = new LinkedHashMap<>();
            verifyBody.put("auth_algo", authAlgo != null ? authAlgo : "SHA256withRSA");
            verifyBody.put("cert_url", certUrl != null ? certUrl : "");
            verifyBody.put("transmission_id", transmissionId);
            verifyBody.put("transmission_sig", transmissionSig);
            verifyBody.put("transmission_time", transmissionTime != null ? transmissionTime : "");
            verifyBody.put("webhook_id", webhookId);
            verifyBody.put("webhook_event", objectMapper.readTree(payload));

            HttpHeaders verifyHeaders = new HttpHeaders();
            verifyHeaders.setContentType(MediaType.APPLICATION_JSON);
            verifyHeaders.setBearerAuth(accessToken);
            HttpEntity<Map<String, Object>> verifyRequest = new HttpEntity<>(verifyBody, verifyHeaders);

            Map<String, Object> verifyResponse = rest.postForObject(verifyUrl, verifyRequest, Map.class);
            String status = verifyResponse != null ? (String) verifyResponse.get("verification_status") : null;

            boolean verified = "SUCCESS".equals(status);
            if (!verified) {
                log.error("PayPal webhook verification failed: status={}", status);
            } else {
                log.debug("PayPal webhook signature verified successfully");
            }
            return verified;

        } catch (Exception e) {
            log.error("PayPal webhook verification error: {}", e.getMessage());
            return false;
        }
    }

    private void handlePaypalSuccess(String orderId) {
        if (orderId == null) return;
        paymentRepository.findByProviderPaymentId(orderId).ifPresentOrElse(payment -> {
            if (payment.getStatus() == PaymentStatus.COMPLETED) {
                log.info("PayPal webhook: payment {} already completed, skipping", payment.getId());
                return;
            }
            postPaymentService.completePayment(payment);
            log.info("PayPal webhook: payment succeeded for orderId={}", orderId);
        }, () -> log.warn("PayPal webhook: no payment found for orderId={}", orderId));
    }

    private void handlePaypalFailure(String orderId, String eventType) {
        if (orderId == null) return;
        paymentRepository.findByProviderPaymentId(orderId).ifPresentOrElse(payment -> {
            if (payment.getStatus() == PaymentStatus.COMPLETED) return;
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("PayPal webhook: " + eventType);
            paymentRepository.save(payment);
            postPaymentService.publishPaymentFailedEvent(payment);
            log.warn("PayPal webhook: payment failed for orderId={}, event={}", orderId, eventType);
        }, () -> log.warn("PayPal webhook: no payment found for orderId={}", orderId));
    }
}
