package com.minh.ticket_booking.booking.service.payment;

import com.minh.ticket_booking.booking.config.PayosProperties;
import com.minh.ticket_booking.booking.dto.response.PaymentResponse;
import com.minh.ticket_booking.booking.entity.Payment;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.PaymentProvider;
import com.minh.ticket_booking.booking.exception.PaymentException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Slf4j
@Component
public class PayosPaymentStrategy implements PaymentProviderStrategy {

    private static final String PAYOS_API_URL = "https://api-merchant.payos.vn/v2/payment-requests";
    private final PayosProperties payosProperties;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${app.base-url:http://localhost:8082}")
    private String backendBaseUrl;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    public PayosPaymentStrategy(PayosProperties payosProperties) {
        this.payosProperties = payosProperties;
    }

    @Override
    public PaymentProvider getProvider() {
        return PaymentProvider.PAYOS;
    }

    @Override
    public boolean isAvailable() {
        return payosProperties.getClientId() != null && !payosProperties.getClientId().isBlank()
                && payosProperties.getApiKey() != null && !payosProperties.getApiKey().isBlank()
                && payosProperties.getChecksumKey() != null && !payosProperties.getChecksumKey().isBlank();
    }

    @Override
    @CircuitBreaker(name = "payos")
    @Retry(name = "payos")
    public Payment createPayment(Reservation reservation, Payment payment) {
        try {
            // Use payment.getAmount() (final amount after coupon discounts), not reservation.getTotalAmount()
            // PayOS amount must be integer (VND). For USD amounts, multiply by 100.
            int amountInt = payment.getAmount().intValue();
            if (amountInt < 2000) {
                amountInt = payment.getAmount().movePointRight(2).intValue();
            }

            long orderCode = System.currentTimeMillis() % 1_000_000_000L;

            // PayOS description: max 25 chars, no special chars
            String description = "TK" + orderCode;

            // Return/cancel URLs point to BACKEND callback which then redirects to frontend
            String returnUrl = backendBaseUrl + "/api/v1/payments/callback/payos?orderCode="
                    + orderCode + "&status=PAID";
            String cancelUrl = backendBaseUrl + "/api/v1/payments/callback/payos?orderCode="
                    + orderCode + "&status=CANCELLED";

            // Build signature: HMAC_SHA256 sorted alphabetically by key
            String signatureData = "amount=" + amountInt
                    + "&cancelUrl=" + cancelUrl
                    + "&description=" + description
                    + "&orderCode=" + orderCode
                    + "&returnUrl=" + returnUrl;
            String signature = hmacSHA256(payosProperties.getChecksumKey(), signatureData);

            log.debug("PayOS signature data: {}", signatureData);
            log.debug("PayOS signature: {}", signature);

            // Build request body
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("orderCode", orderCode);
            body.put("amount", amountInt);
            body.put("description", description);
            body.put("cancelUrl", cancelUrl);
            body.put("returnUrl", returnUrl);
            body.put("signature", signature);

            List<Map<String, Object>> items = new ArrayList<>();
            Map<String, Object> item = new LinkedHashMap<>();
            String itemName = reservation.getEvent().getName();
            if (itemName.length() > 50) itemName = itemName.substring(0, 50);
            item.put("name", itemName);
            item.put("quantity", Math.max(reservation.getItems().size(), 1));
            item.put("price", amountInt / Math.max(reservation.getItems().size(), 1));
            items.add(item);
            body.put("items", items);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-client-id", payosProperties.getClientId());
            headers.set("x-api-key", payosProperties.getApiKey());

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            log.info("PayOS request body: {}", body);

            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.postForObject(PAYOS_API_URL, request, Map.class);

            if (response == null) {
                throw new RuntimeException("Empty response from PayOS");
            }

            String code = String.valueOf(response.get("code"));
            if (!"00".equals(code)) {
                String desc = String.valueOf(response.get("desc"));
                log.error("PayOS API error: code={}, desc={}", code, desc);
                throw new RuntimeException("PayOS API error: " + desc);
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) response.get("data");
            String checkoutUrl = (String) data.get("checkoutUrl");

            payment.setProviderPaymentId(String.valueOf(orderCode));
            payment.setProviderClientSecret(checkoutUrl);
            log.info("PayOS payment link created: orderCode={}, url={}", orderCode, checkoutUrl);
            return payment;

        } catch (Exception e) {
            log.error("PayOS error for reservation {}: {}", reservation.getId(), e.getMessage(), e);
            throw PaymentException.payosError(e.getMessage());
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
                .checkoutUrl(payment.getProviderClientSecret())
                .completedAt(payment.getCompletedAt())
                .createdAt(payment.getCreatedAt())
                .build();
    }

    /**
     * Verify payment status by querying PayOS API, not trusting the redirect status parameter.
     * Returns the verified status string (e.g., "PAID", "CANCELLED", "PENDING") or null if verification fails.
     */
    @CircuitBreaker(name = "payos")
    @Retry(name = "payos")
    public String verifyPaymentStatus(String orderCode) {
        try {
            String url = PAYOS_API_URL + "/" + orderCode;

            HttpHeaders headers = new HttpHeaders();
            headers.set("x-client-id", payosProperties.getClientId());
            headers.set("x-api-key", payosProperties.getApiKey());

            HttpEntity<Void> request = new HttpEntity<>(headers);

            @SuppressWarnings("unchecked")
            ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.GET, request, Map.class);

            if (response.getBody() == null) {
                log.error("PayOS verify: empty response for orderCode={}", orderCode);
                return null;
            }

            String code = String.valueOf(response.getBody().get("code"));
            if (!"00".equals(code)) {
                log.error("PayOS verify error: code={} for orderCode={}", code, orderCode);
                return null;
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) response.getBody().get("data");
            if (data == null) {
                return null;
            }

            String verifiedStatus = String.valueOf(data.get("status"));
            log.info("PayOS verified status for orderCode={}: {}", orderCode, verifiedStatus);
            return verifiedStatus;

        } catch (Exception e) {
            log.error("PayOS verify failed for orderCode={}: {}", orderCode, e.getMessage());
            return null;
        }
    }

    private String hmacSHA256(String key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKeySpec = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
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
}
