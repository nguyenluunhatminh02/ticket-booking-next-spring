package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.response.SeatResponse;
import com.minh.ticket_booking.booking.entity.Seat;
import com.minh.ticket_booking.booking.entity.TicketTier;
import com.minh.ticket_booking.booking.entity.enums.SeatStatus;
import com.minh.ticket_booking.booking.repository.SeatRepository;
import com.minh.ticket_booking.booking.repository.TicketTierRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Smart Seat Finder: finds the best adjacent seats for a group.
 * 
 * Algorithm:
 * 1. Groups available seats by section and row
 * 2. Finds contiguous blocks of N available seats
 * 3. Scores each block by:
 *    - Distance from center (lower = better)
 *    - Row proximity to stage (lower row = better)
 *    - Price efficiency
 * 4. Returns the top suggestions sorted by score
 *
 * Dynamic Pricing:
 * - Calculates demand-based price adjustments based on fill rate
 * - Low availability → higher prices (surge)
 * - High availability → lower prices (discount)
 * - Combines with existing time-based phases (early bird / regular / last minute)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmartSeatService {

    private final SeatRepository seatRepository;
    private final TicketTierRepository ticketTierRepository;

    // Dynamic pricing thresholds
    private static final double HIGH_DEMAND_THRESHOLD = 0.80; // 80% sold → surge pricing
    private static final double LOW_DEMAND_THRESHOLD = 0.30;  // <30% sold → discount
    private static final BigDecimal MAX_SURGE_MULTIPLIER = new BigDecimal("1.50"); // +50% max
    private static final BigDecimal MAX_DISCOUNT_MULTIPLIER = new BigDecimal("0.85"); // -15% max

    /**
     * Find the best N adjacent seats for a group.
     *
     * @param eventId the event
     * @param quantity number of adjacent seats needed
     * @param tierId optional: filter by tier
     * @param preferredSection optional: prefer this section
     * @return list of seat suggestion groups, scored and sorted
     */
    @Transactional(readOnly = true)
    public List<SeatSuggestion> findBestSeats(UUID eventId, int quantity,
                                               UUID tierId, String preferredSection) {
        List<Seat> availableSeats;
        if (tierId != null) {
            availableSeats = seatRepository.findAvailableByEventId(eventId).stream()
                    .filter(s -> s.getTier() != null && s.getTier().getId().equals(tierId))
                    .toList();
        } else {
            availableSeats = seatRepository.findAvailableByEventId(eventId);
        }

        if (availableSeats.isEmpty()) {
            return List.of();
        }

        // Group by section → row → sorted by seat number
        Map<String, Map<String, List<Seat>>> grouped = availableSeats.stream()
                .collect(Collectors.groupingBy(
                        Seat::getSection,
                        Collectors.groupingBy(
                                Seat::getRowName,
                                Collectors.toList()
                        )
                ));

        List<SeatSuggestion> suggestions = new ArrayList<>();

        for (var sectionEntry : grouped.entrySet()) {
            String section = sectionEntry.getKey();
            for (var rowEntry : sectionEntry.getValue().entrySet()) {
                String row = rowEntry.getKey();
                List<Seat> rowSeats = rowEntry.getValue().stream()
                        .sorted(Comparator.comparingInt(Seat::getSeatNumber))
                        .toList();

                // Find all contiguous blocks of size >= quantity
                List<List<Seat>> blocks = findContiguousBlocks(rowSeats, quantity);
                for (List<Seat> block : blocks) {
                    double score = scoreBlock(block, preferredSection);
                    BigDecimal totalPrice = block.stream()
                            .map(Seat::getEffectivePrice)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    suggestions.add(new SeatSuggestion(
                            block.stream().map(BookingMapper::toSeatResponse).toList(),
                            section,
                            row,
                            totalPrice,
                            score,
                            block.size()
                    ));
                }
            }
        }

        // Sort by score (lower = better) and return top 5
        suggestions.sort(Comparator.comparingDouble(SeatSuggestion::score));
        return suggestions.stream().limit(5).toList();
    }

    /**
     * Calculate dynamic price for a tier based on current demand.
     *
     * @param tierId the ticket tier
     * @return pricing info with base price, dynamic price, and multiplier
     */
    @Transactional(readOnly = true)
    public DynamicPriceInfo getDynamicPrice(UUID tierId) {
        TicketTier tier = ticketTierRepository.findById(tierId)
                .orElseThrow(() -> new IllegalArgumentException("Tier not found: " + tierId));

        BigDecimal basePrice = tier.getEffectivePrice(); // Already considers early bird / last minute
        double fillRate = calculateFillRate(tier);
        BigDecimal multiplier = calculateMultiplier(fillRate);
        BigDecimal dynamicPrice = basePrice.multiply(multiplier).setScale(2, RoundingMode.HALF_UP);

        String reason;
        if (fillRate >= HIGH_DEMAND_THRESHOLD) {
            reason = "High demand - " + (int)(fillRate * 100) + "% sold";
        } else if (fillRate <= LOW_DEMAND_THRESHOLD) {
            reason = "Early bird discount - only " + (int)(fillRate * 100) + "% sold";
        } else {
            reason = "Standard pricing";
        }

        return new DynamicPriceInfo(
                basePrice,
                dynamicPrice,
                multiplier,
                fillRate,
                tier.getAvailableQuantity(),
                tier.getTotalQuantity(),
                reason
        );
    }

    /**
     * Calculate dynamic prices for all tiers of an event.
     */
    @Transactional(readOnly = true)
    public Map<UUID, DynamicPriceInfo> getEventDynamicPrices(UUID eventId) {
        List<TicketTier> tiers = ticketTierRepository.findByEventIdOrderBySortOrder(eventId);
        Map<UUID, DynamicPriceInfo> prices = new LinkedHashMap<>();
        for (TicketTier tier : tiers) {
            BigDecimal basePrice = tier.getEffectivePrice();
            double fillRate = calculateFillRate(tier);
            BigDecimal multiplier = calculateMultiplier(fillRate);
            BigDecimal dynamicPrice = basePrice.multiply(multiplier).setScale(2, RoundingMode.HALF_UP);

            String reason;
            if (fillRate >= HIGH_DEMAND_THRESHOLD) {
                reason = "High demand - " + (int)(fillRate * 100) + "% sold";
            } else if (fillRate <= LOW_DEMAND_THRESHOLD) {
                reason = "Early bird discount - only " + (int)(fillRate * 100) + "% sold";
            } else {
                reason = "Standard pricing";
            }

            prices.put(tier.getId(), new DynamicPriceInfo(
                    basePrice, dynamicPrice, multiplier, fillRate,
                    tier.getAvailableQuantity(), tier.getTotalQuantity(), reason));
        }
        return prices;
    }

    // === Adjacent seat algorithm ===

    /**
     * Find all contiguous blocks of available seats of at least the given size.
     * Adjacent means consecutive seat numbers with no gaps.
     */
    private List<List<Seat>> findContiguousBlocks(List<Seat> sortedSeats, int minSize) {
        List<List<Seat>> blocks = new ArrayList<>();
        if (sortedSeats.size() < minSize) return blocks;

        List<Seat> currentBlock = new ArrayList<>();
        currentBlock.add(sortedSeats.get(0));

        for (int i = 1; i < sortedSeats.size(); i++) {
            Seat prev = sortedSeats.get(i - 1);
            Seat curr = sortedSeats.get(i);

            if (curr.getSeatNumber() == prev.getSeatNumber() + 1) {
                // Contiguous
                currentBlock.add(curr);
            } else {
                // Gap found, process current block
                if (currentBlock.size() >= minSize) {
                    // Extract all sliding windows of size minSize
                    addSlidingWindows(blocks, currentBlock, minSize);
                }
                currentBlock = new ArrayList<>();
                currentBlock.add(curr);
            }
        }

        // Process last block
        if (currentBlock.size() >= minSize) {
            addSlidingWindows(blocks, currentBlock, minSize);
        }

        return blocks;
    }

    private void addSlidingWindows(List<List<Seat>> result, List<Seat> block, int windowSize) {
        for (int i = 0; i <= block.size() - windowSize; i++) {
            result.add(new ArrayList<>(block.subList(i, i + windowSize)));
        }
    }

    /**
     * Score a block of seats. Lower = better.
     *
     * Factors:
     * - Distance from center seat in row (center is best for viewing)
     * - Row number (lower = closer to stage, better)
     * - Section preference bonus
     */
    private double scoreBlock(List<Seat> block, String preferredSection) {
        double avgSeatNumber = block.stream()
                .mapToInt(Seat::getSeatNumber)
                .average()
                .orElse(0);

        // Assume center of a typical row is around seat 10-15
        double centerDistance = Math.abs(avgSeatNumber - 12.5);

        // Row distance (parse row name, e.g., "A"=1, "B"=2, etc.)
        String rowName = block.get(0).getRowName();
        double rowScore = parseRowNumber(rowName);

        // Section preference
        String section = block.get(0).getSection();
        double sectionBonus = 0;
        if (preferredSection != null && section.equalsIgnoreCase(preferredSection)) {
            sectionBonus = -5; // Lower score = better
        }

        return centerDistance * 1.0 + rowScore * 2.0 + sectionBonus;
    }

    private double parseRowNumber(String rowName) {
        try {
            return Integer.parseInt(rowName);
        } catch (NumberFormatException e) {
            // Alphabetic: A=1, B=2, ..., Z=26
            if (rowName.length() == 1 && Character.isLetter(rowName.charAt(0))) {
                return Character.toUpperCase(rowName.charAt(0)) - 'A' + 1;
            }
            return 10; // Default middle value
        }
    }

    // === Dynamic pricing calculation ===

    private double calculateFillRate(TicketTier tier) {
        if (tier.getTotalQuantity() == 0) return 0;
        int sold = tier.getTotalQuantity() - tier.getAvailableQuantity();
        return (double) sold / tier.getTotalQuantity();
    }

    private BigDecimal calculateMultiplier(double fillRate) {
        if (fillRate >= HIGH_DEMAND_THRESHOLD) {
            // Linear scale from 1.0 to MAX_SURGE between 80% and 100%
            double surgeRange = 1.0 - HIGH_DEMAND_THRESHOLD;
            double surgePosition = (fillRate - HIGH_DEMAND_THRESHOLD) / surgeRange;
            double multiplierValue = 1.0 + surgePosition * (MAX_SURGE_MULTIPLIER.doubleValue() - 1.0);
            return BigDecimal.valueOf(Math.min(multiplierValue, MAX_SURGE_MULTIPLIER.doubleValue()))
                    .setScale(4, RoundingMode.HALF_UP);
        } else if (fillRate <= LOW_DEMAND_THRESHOLD) {
            // Linear scale from MAX_DISCOUNT to 1.0 between 0% and 30%
            double discountPosition = fillRate / LOW_DEMAND_THRESHOLD;
            double multiplierValue = MAX_DISCOUNT_MULTIPLIER.doubleValue() + discountPosition * (1.0 - MAX_DISCOUNT_MULTIPLIER.doubleValue());
            return BigDecimal.valueOf(Math.max(multiplierValue, MAX_DISCOUNT_MULTIPLIER.doubleValue()))
                    .setScale(4, RoundingMode.HALF_UP);
        }
        return BigDecimal.ONE;
    }

    // === DTOs ===

    public record SeatSuggestion(
            List<SeatResponse> seats,
            String section,
            String row,
            BigDecimal totalPrice,
            double score,
            int seatCount
    ) {}

    public record DynamicPriceInfo(
            BigDecimal basePrice,
            BigDecimal dynamicPrice,
            BigDecimal multiplier,
            double fillRate,
            int availableQuantity,
            int totalQuantity,
            String reason
    ) {}
}
