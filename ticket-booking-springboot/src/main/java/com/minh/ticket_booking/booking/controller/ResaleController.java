package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.ResaleListingRequest;
import com.minh.ticket_booking.booking.dto.response.ResaleListingResponse;
import com.minh.ticket_booking.booking.service.ResaleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/resale")
@RequiredArgsConstructor
public class ResaleController {

    private final ResaleService resaleService;

    /**
     * List a ticket for resale on the marketplace.
     */
    @PostMapping("/list")
    public ResponseEntity<ResaleListingResponse> listForResale(
            @Valid @RequestBody ResaleListingRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.ok(resaleService.listForResale(
                request.getTicketId(), request.getAskingPrice(), user));
    }

    /**
     * Lock a listing for purchase (10 min window).
     */
    @PostMapping("/{listingId}/lock")
    public ResponseEntity<ResaleListingResponse> lockForPurchase(
            @PathVariable UUID listingId,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.ok(resaleService.lockForPurchase(listingId, user));
    }

    /**
     * Complete the purchase of a locked listing.
     */
    @PostMapping("/{listingId}/purchase")
    public ResponseEntity<ResaleListingResponse> completePurchase(
            @PathVariable UUID listingId,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.ok(resaleService.completePurchase(listingId, user));
    }

    /**
     * Cancel a listing (seller only).
     */
    @PostMapping("/{listingId}/cancel")
    public ResponseEntity<ResaleListingResponse> cancelListing(
            @PathVariable UUID listingId,
            @AuthenticationPrincipal UserPrincipal principal) {
        User user = principal.toUser();
        return ResponseEntity.ok(resaleService.cancelListing(listingId, user));
    }

    /**
     * Browse marketplace listings for a specific event.
     */
    @GetMapping("/event/{eventId}")
    public ResponseEntity<Page<ResaleListingResponse>> getEventListings(
            @PathVariable UUID eventId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(resaleService.getMarketplaceListings(eventId, pageable));
    }

    /**
     * Browse all marketplace listings.
     */
    @GetMapping("/marketplace")
    public ResponseEntity<Page<ResaleListingResponse>> getAllListings(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(resaleService.getAllMarketplaceListings(pageable));
    }

    /**
     * Get my listings (seller view).
     */
    @GetMapping("/my-listings")
    public ResponseEntity<Page<ResaleListingResponse>> getMyListings(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(resaleService.getMyListings(principal.getId(), pageable));
    }

    /**
     * Get listing details.
     */
    @GetMapping("/{listingId}")
    public ResponseEntity<ResaleListingResponse> getListingDetails(@PathVariable UUID listingId) {
        return ResponseEntity.ok(resaleService.getListingDetails(listingId));
    }
}
