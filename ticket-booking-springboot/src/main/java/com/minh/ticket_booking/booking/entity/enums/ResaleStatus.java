package com.minh.ticket_booking.booking.entity.enums;

/**
 * State machine for resale ticket listings.
 *
 * Transitions:
 *   LISTED → LOCKED (buyer initiates purchase)
 *   LOCKED → SOLD (payment confirmed)
 *   LOCKED → LISTED (payment timeout/cancel)
 *   LISTED → CANCELLED (seller cancels listing)
 *   LOCKED → CANCELLED (admin cancels)
 */
public enum ResaleStatus {
    LISTED,     // Available for purchase on marketplace
    LOCKED,     // Buyer initiated purchase, waiting for payment
    SOLD,       // Transaction complete, ticket transferred
    CANCELLED,  // Listing cancelled by seller or admin
    EXPIRED     // Listing expired (event date passed)
}
