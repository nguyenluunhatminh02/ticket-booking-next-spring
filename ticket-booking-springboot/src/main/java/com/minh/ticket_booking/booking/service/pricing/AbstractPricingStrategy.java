package com.minh.ticket_booking.booking.service.pricing;

import com.minh.ticket_booking.booking.entity.TicketTier;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Abstract base class for pricing calculations.
 *
 * Design Pattern: Template Method
 *
 * Defines the skeleton algorithm for price calculation:
 *   1. getBasePrice() — the starting price
 *   2. applyDiscount() — phase/time-based discount (hook for subclasses)
 *   3. applyGroupDiscount() — group booking discount (hook for subclasses)
 *   4. applyFinalAdjustment() — rounding, fees, etc. (hook for subclasses)
 *
 * Subclasses override specific steps to customize pricing behavior
 * without changing the overall algorithm structure.
 */
@Slf4j
public abstract class AbstractPricingStrategy {

    /**
     * Template Method — fixed algorithm, subclasses override hooks.
     */
    public final BigDecimal calculatePrice(TicketTier tier, int quantity, Instant purchaseTime) {
        BigDecimal basePrice = getBasePrice(tier);
        log.debug("Pricing [{}] — base: {}", getStrategyName(), basePrice);

        BigDecimal afterDiscount = applyDiscount(tier, basePrice, purchaseTime);
        log.debug("Pricing [{}] — after discount: {}", getStrategyName(), afterDiscount);

        BigDecimal afterGroup = applyGroupDiscount(tier, afterDiscount, quantity);
        log.debug("Pricing [{}] — after group: {}", getStrategyName(), afterGroup);

        BigDecimal finalPrice = applyFinalAdjustment(afterGroup, quantity);
        log.debug("Pricing [{}] — final per-ticket: {}", getStrategyName(), finalPrice);

        return finalPrice.setScale(2, RoundingMode.HALF_UP);
    }

    /** Strategy name for logging */
    public abstract String getStrategyName();

    /** Step 1: Get base price from tier */
    protected BigDecimal getBasePrice(TicketTier tier) {
        return tier.getPrice();
    }

    /** Step 2: Apply time/phase-based discount (override in subclasses) */
    protected abstract BigDecimal applyDiscount(TicketTier tier, BigDecimal price, Instant purchaseTime);

    /** Step 3: Apply group discount (override in subclasses) */
    protected BigDecimal applyGroupDiscount(TicketTier tier, BigDecimal price, int quantity) {
        if (tier.getGroupMinQuantity() != null && quantity >= tier.getGroupMinQuantity()
                && tier.getGroupDiscountPercent() != null) {
            BigDecimal discount = price.multiply(tier.getGroupDiscountPercent())
                    .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            return price.subtract(discount);
        }
        return price;
    }

    /** Step 4: Final adjustment — rounding, service fees, etc. (override in subclasses) */
    protected BigDecimal applyFinalAdjustment(BigDecimal price, int quantity) {
        return price; // Default: no adjustment
    }
}
