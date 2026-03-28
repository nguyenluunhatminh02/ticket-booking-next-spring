package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.booking.entity.TicketTier;
import com.minh.ticket_booking.booking.repository.TicketTierRepository;
import com.minh.ticket_booking.booking.service.notification.NotificationDispatcher;
import com.minh.ticket_booking.booking.service.pricing.PricingEngine;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;

/**
 * Demo/Test controller to showcase and verify design patterns.
 *
 * Patterns verified:
 * - Strategy Pattern: Payment providers, Notification channels, Pricing strategies
 * - Template Method: Pricing engine (Standard vs Premium)
 * - Chain of Responsibility: Check-in validators
 * - Saga Pattern: Booking orchestration (see SagaController)
 * - Facade Pattern: PaymentService
 * - Observer Pattern: Kafka events
 */
@RestController
@RequestMapping("/api/v1/patterns")
@RequiredArgsConstructor
public class DesignPatternController {

    private final PricingEngine pricingEngine;
    private final NotificationDispatcher notificationDispatcher;
    private final TicketTierRepository ticketTierRepository;

    /**
     * Test pricing strategy + template method pattern.
     * Calculates price for a tier using the resolved pricing strategy.
     */
    @GetMapping("/pricing/{tierId}")
    public ResponseEntity<Map<String, Object>> testPricing(
            @PathVariable UUID tierId,
            @RequestParam(defaultValue = "1") int quantity) {
        TicketTier tier = ticketTierRepository.findById(tierId)
                .orElseThrow(() -> new RuntimeException("Tier not found"));

        BigDecimal price = pricingEngine.calculatePrice(tier, quantity);
        BigDecimal totalPrice = price.multiply(BigDecimal.valueOf(quantity));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pattern", "Strategy + Template Method");
        result.put("tierName", tier.getName());
        result.put("basePrice", tier.getPrice());
        result.put("calculatedPricePerTicket", price);
        result.put("quantity", quantity);
        result.put("totalPrice", totalPrice);
        result.put("availableStrategies", pricingEngine.getAvailableStrategies());
        return ResponseEntity.ok(result);
    }

    /**
     * Test notification strategy pattern.
     * Lists available notification channels.
     */
    @GetMapping("/notifications/channels")
    public ResponseEntity<Map<String, Object>> testNotificationChannels() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pattern", "Strategy Pattern (Notification)");
        result.put("availableChannels", notificationDispatcher.getAvailableChannels());
        return ResponseEntity.ok(result);
    }

    /**
     * Summary of all design patterns used in the project.
     */
    @GetMapping("/summary")
    public ResponseEntity<List<Map<String, Object>>> getPatternSummary() {
        List<Map<String, Object>> patterns = new ArrayList<>();

        patterns.add(Map.of(
                "pattern", "Saga (Orchestration)",
                "location", "service/saga/*",
                "description", "Distributed transaction: Reserve → Pay → Issue Tickets with compensation rollback",
                "endpoint", "POST /api/v1/saga/book"
        ));

        patterns.add(Map.of(
                "pattern", "Strategy (Payment)",
                "location", "service/payment/PaymentProviderStrategy",
                "description", "Runtime selection of payment provider: Stripe, PayPal, PayOS",
                "endpoint", "POST /api/v1/payments/initiate"
        ));

        patterns.add(Map.of(
                "pattern", "Strategy (Notification)",
                "location", "service/notification/NotificationStrategy",
                "description", "Multi-channel notifications: Email, In-App (WebSocket)",
                "endpoint", "GET /api/v1/patterns/notifications/channels"
        ));

        patterns.add(Map.of(
                "pattern", "Strategy + Template Method (Pricing)",
                "location", "service/pricing/AbstractPricingStrategy",
                "description", "Pluggable pricing: Standard (early-bird/last-minute), Premium (+ service fee)",
                "endpoint", "GET /api/v1/patterns/pricing/{tierId}"
        ));

        patterns.add(Map.of(
                "pattern", "Chain of Responsibility (Check-in)",
                "location", "service/checkin/CheckInValidationChain",
                "description", "Ordered validators: TicketStatus → DuplicateCheckIn → extensible via @Order",
                "endpoint", "POST /api/v1/check-in"
        ));

        patterns.add(Map.of(
                "pattern", "Facade (Payment)",
                "location", "service/PaymentService",
                "description", "Simplifies payment subsystem: webhooks, callbacks, refunds, providers",
                "endpoint", "POST /api/v1/payments/*"
        ));

        patterns.add(Map.of(
                "pattern", "Observer (Kafka Events)",
                "location", "event/EventProducer + EventConsumer",
                "description", "Async event-driven: ticket.booked, payment.completed, reservation.created, etc.",
                "endpoint", "Internal — triggered by services"
        ));

        patterns.add(Map.of(
                "pattern", "Specification (Event Filtering)",
                "location", "specification/EventSpecification",
                "description", "Composable query predicates for event search",
                "endpoint", "GET /api/v1/events?category=&city=&status="
        ));

        patterns.add(Map.of(
                "pattern", "Circuit Breaker + Retry",
                "location", "payment strategies (Resilience4j)",
                "description", "Fault-tolerant external API calls with circuit breaker and retry",
                "endpoint", "Internal — payment provider calls"
        ));

        return ResponseEntity.ok(patterns);
    }
}
