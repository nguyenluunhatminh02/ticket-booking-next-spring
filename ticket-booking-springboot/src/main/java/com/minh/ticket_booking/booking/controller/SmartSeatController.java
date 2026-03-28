package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.booking.service.SmartSeatService;
import com.minh.ticket_booking.booking.service.SmartSeatService.DynamicPriceInfo;
import com.minh.ticket_booking.booking.service.SmartSeatService.SeatSuggestion;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/smart-seats")
@RequiredArgsConstructor
public class SmartSeatController {

    private final SmartSeatService smartSeatService;

    /**
     * Find the best adjacent seats for a group.
     *
     * @param eventId event to search in
     * @param quantity number of seats needed
     * @param tierId optional: filter by ticket tier
     * @param section optional: preferred section
     */
    @GetMapping("/suggest/{eventId}")
    public ResponseEntity<List<SeatSuggestion>> suggestSeats(
            @PathVariable UUID eventId,
            @RequestParam int quantity,
            @RequestParam(required = false) UUID tierId,
            @RequestParam(required = false) String section) {
        if (quantity < 1 || quantity > 20) {
            throw new IllegalArgumentException("Quantity must be between 1 and 20");
        }
        return ResponseEntity.ok(smartSeatService.findBestSeats(eventId, quantity, tierId, section));
    }

    /**
     * Get dynamic price for a specific ticket tier based on current demand.
     */
    @GetMapping("/pricing/{tierId}")
    public ResponseEntity<DynamicPriceInfo> getDynamicPrice(@PathVariable UUID tierId) {
        return ResponseEntity.ok(smartSeatService.getDynamicPrice(tierId));
    }

    /**
     * Get dynamic prices for all tiers of an event.
     */
    @GetMapping("/pricing/event/{eventId}")
    public ResponseEntity<Map<UUID, DynamicPriceInfo>> getEventPricing(@PathVariable UUID eventId) {
        return ResponseEntity.ok(smartSeatService.getEventDynamicPrices(eventId));
    }
}
