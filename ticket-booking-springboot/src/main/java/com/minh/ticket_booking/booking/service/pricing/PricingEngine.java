package com.minh.ticket_booking.booking.service.pricing;

import com.minh.ticket_booking.booking.entity.TicketTier;
import com.minh.ticket_booking.booking.entity.enums.TierType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pricing Engine — selects the appropriate pricing strategy based on tier type.
 *
 * Design Patterns:
 * - Strategy: Runtime strategy selection based on tier type
 * - Template Method: Each strategy defines the pricing algorithm skeleton
 */
@Slf4j
@Service
public class PricingEngine {

    private final Map<String, AbstractPricingStrategy> strategies;

    public PricingEngine(List<AbstractPricingStrategy> strategyList) {
        this.strategies = strategyList.stream()
                .collect(Collectors.toMap(AbstractPricingStrategy::getStrategyName, Function.identity()));
        log.info("PricingEngine initialized with strategies: {}", strategies.keySet());
    }

    /**
     * Calculate per-ticket price using the appropriate pricing strategy.
     */
    public BigDecimal calculatePrice(TicketTier tier, int quantity) {
        String strategyName = resolveStrategy(tier);
        AbstractPricingStrategy strategy = strategies.getOrDefault(strategyName,
                strategies.get("STANDARD"));

        BigDecimal price = strategy.calculatePrice(tier, quantity, Instant.now());
        log.info("PricingEngine — tier: {}, strategy: {}, quantity: {}, price: {}",
                tier.getName(), strategyName, quantity, price);
        return price;
    }

    /** Resolve which strategy to use based on tier properties */
    private String resolveStrategy(TicketTier tier) {
        if (tier.getName() != null && (tier.getName().toUpperCase().contains("VIP")
                || tier.getName().toUpperCase().contains("PREMIUM"))) {
            return "PREMIUM";
        }
        return "STANDARD";
    }

    /** Get available strategies */
    public List<String> getAvailableStrategies() {
        return List.copyOf(strategies.keySet());
    }
}
