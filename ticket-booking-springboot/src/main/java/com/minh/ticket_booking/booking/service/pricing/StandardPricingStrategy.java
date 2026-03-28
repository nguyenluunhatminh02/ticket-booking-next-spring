package com.minh.ticket_booking.booking.service.pricing;

import com.minh.ticket_booking.booking.entity.TicketTier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Standard pricing — applies early-bird / last-minute price phases.
 * Template Method Pattern: overrides the discount step.
 */
@Component
public class StandardPricingStrategy extends AbstractPricingStrategy {

    @Override
    public String getStrategyName() {
        return "STANDARD";
    }

    @Override
    protected BigDecimal applyDiscount(TicketTier tier, BigDecimal price, Instant purchaseTime) {
        // Early Bird
        if (tier.getEarlyBirdPrice() != null && tier.getEarlyBirdEndDate() != null
                && purchaseTime.isBefore(tier.getEarlyBirdEndDate())) {
            return tier.getEarlyBirdPrice();
        }
        // Last Minute
        if (tier.getLastMinutePrice() != null && tier.getLastMinuteStartDate() != null
                && purchaseTime.isAfter(tier.getLastMinuteStartDate())) {
            return tier.getLastMinutePrice();
        }
        return price;
    }
}
