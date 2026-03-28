package com.minh.ticket_booking.booking.service.pricing;

import com.minh.ticket_booking.booking.entity.TicketTier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * VIP/Premium pricing — adds a service fee on top of standard pricing.
 * Template Method Pattern: overrides discount + final adjustment steps.
 */
@Component
public class PremiumPricingStrategy extends AbstractPricingStrategy {

    private static final BigDecimal SERVICE_FEE_RATE = new BigDecimal("0.05"); // 5% service fee

    @Override
    public String getStrategyName() {
        return "PREMIUM";
    }

    @Override
    protected BigDecimal applyDiscount(TicketTier tier, BigDecimal price, Instant purchaseTime) {
        // Premium tiers don't get early-bird discounts
        return price;
    }

    @Override
    protected BigDecimal applyFinalAdjustment(BigDecimal price, int quantity) {
        // Add 5% service fee for premium tickets
        BigDecimal fee = price.multiply(SERVICE_FEE_RATE);
        return price.add(fee);
    }
}
