package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.auth.service.EmailService;
import com.minh.ticket_booking.booking.dto.BookingMapper;
import com.minh.ticket_booking.booking.dto.response.ResaleListingResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.ResaleStatus;
import com.minh.ticket_booking.booking.entity.enums.TicketStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.repository.ResaleListingRepository;
import com.minh.ticket_booking.booking.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Official Resale Marketplace service.
 * 
 * Flow:
 * 1. Seller lists a valid ticket for resale → ticket status stays VALID (still usable until sold)
 * 2. Buyer locks the listing (10 min) → listing moves to LOCKED
 * 3. Buyer completes payment → old ticket CANCELLED, new ticket issued to buyer
 * 4. Seller sees payout (asking price - platform fee)
 *
 * Safety:
 * - Distributed lock per listing to prevent race conditions
 * - Optimistic locking on ResaleListing entity
 * - Transaction management ensures atomic ticket transfer
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResaleService {

    private final ResaleListingRepository resaleListingRepository;
    private final TicketRepository ticketRepository;
    private final TicketService ticketService;
    private final EmailService emailService;
    private final RedissonClient redissonClient;

    private static final BigDecimal MAX_MARKUP_PERCENT = new BigDecimal("150"); // Max 150% of original price
    private static final BigDecimal PLATFORM_FEE_PERCENT = new BigDecimal("5.00"); // 5% platform fee

    // === List ticket for resale ===

    @Transactional
    public ResaleListingResponse listForResale(UUID ticketId, BigDecimal askingPrice, User seller) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket", "id", ticketId));

        // Validate ownership
        if (!ticket.getUser().getId().equals(seller.getId())) {
            throw new BookingException("You can only resell your own tickets", HttpStatus.FORBIDDEN);
        }

        // Validate ticket status
        if (ticket.getStatus() != TicketStatus.VALID) {
            throw new BookingException("Only valid tickets can be listed for resale. Current status: " + ticket.getStatus(), HttpStatus.BAD_REQUEST);
        }

        // Check if already listed
        if (resaleListingRepository.existsByOriginalTicketIdAndStatusIn(
                ticketId, List.of(ResaleStatus.LISTED, ResaleStatus.LOCKED))) {
            throw new BookingException("This ticket is already listed for resale", HttpStatus.CONFLICT);
        }

        // Validate event hasn't passed
        Event event = ticket.getEvent();
        if (event.getEventDate() != null && event.getEventDate().isBefore(Instant.now())) {
            throw new BookingException("Cannot resell tickets for past events", HttpStatus.BAD_REQUEST);
        }

        // Validate asking price (anti-scalping: max 150% of original)
        BigDecimal originalPrice = ticket.getPrice();
        BigDecimal maxPrice = originalPrice.multiply(MAX_MARKUP_PERCENT).divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
        if (askingPrice.compareTo(maxPrice) > 0) {
            throw new BookingException("Asking price cannot exceed " + MAX_MARKUP_PERCENT + "% of the original price ($" + maxPrice + ")", HttpStatus.BAD_REQUEST);
        }
        if (askingPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BookingException("Asking price must be positive", HttpStatus.BAD_REQUEST);
        }

        ResaleListing listing = ResaleListing.builder()
                .originalTicket(ticket)
                .event(event)
                .seller(seller)
                .askingPrice(askingPrice)
                .originalPrice(originalPrice)
                .currency(ticket.getCurrency())
                .platformFeePercent(PLATFORM_FEE_PERCENT)
                .status(ResaleStatus.LISTED)
                .build();

        resaleListingRepository.save(listing);
        log.info("Ticket {} listed for resale at ${} by user {}", ticketId, askingPrice, seller.getId());

        return BookingMapper.toResaleListingResponse(listing);
    }

    // === Lock listing for purchase ===

    @Transactional
    public ResaleListingResponse lockForPurchase(UUID listingId, User buyer) {
        String lockName = "resale:lock:" + listingId;
        RLock lock = redissonClient.getLock(lockName);

        try {
            if (!lock.tryLock(5, 30, TimeUnit.SECONDS)) {
                throw new BookingException("Could not acquire lock on listing. Please try again.", HttpStatus.SERVICE_UNAVAILABLE);
            }

            ResaleListing listing = resaleListingRepository.findByIdWithDetails(listingId)
                    .orElseThrow(() -> new ResourceNotFoundException("ResaleListing", "id", listingId));

            // Cannot buy your own listing
            if (listing.getSeller().getId().equals(buyer.getId())) {
                throw new BookingException("You cannot purchase your own listing", HttpStatus.BAD_REQUEST);
            }

            // Release expired lock if any
            if (listing.isLockExpired()) {
                listing.releaseLock();
                log.info("Released expired lock on listing {}", listingId);
            }

            // Lock for buyer 
            listing.lock(buyer);
            resaleListingRepository.save(listing);

            log.info("Listing {} locked by buyer {} until {}", listingId, buyer.getId(), listing.getLockExpiresAt());
            return BookingMapper.toResaleListingResponse(listing);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BookingException("Lock operation interrupted", HttpStatus.SERVICE_UNAVAILABLE);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    // === Complete resale transaction (after payment) ===

    @Transactional
    public ResaleListingResponse completePurchase(UUID listingId, User buyer) {
        String lockName = "resale:lock:" + listingId;
        RLock lock = redissonClient.getLock(lockName);

        try {
            if (!lock.tryLock(5, 30, TimeUnit.SECONDS)) {
                throw new BookingException("Could not acquire lock. Please try again.", HttpStatus.SERVICE_UNAVAILABLE);
            }

            ResaleListing listing = resaleListingRepository.findByIdWithDetails(listingId)
                    .orElseThrow(() -> new ResourceNotFoundException("ResaleListing", "id", listingId));

            // Validate state
            if (listing.getStatus() != ResaleStatus.LOCKED) {
                throw new BookingException("Listing is not in LOCKED status: " + listing.getStatus(), HttpStatus.BAD_REQUEST);
            }
            if (!listing.getBuyer().getId().equals(buyer.getId())) {
                throw new BookingException("This listing is not locked by you", HttpStatus.FORBIDDEN);
            }
            if (listing.isLockExpired()) {
                listing.releaseLock();
                resaleListingRepository.save(listing);
                throw new BookingException("Lock has expired. Please try again.", HttpStatus.GONE);
            }

            // === ATOMIC TICKET TRANSFER ===

            // 1. Cancel original ticket
            Ticket originalTicket = listing.getOriginalTicket();
            originalTicket.setStatus(TicketStatus.CANCELLED);
            originalTicket.setCancelledAt(Instant.now());
            ticketRepository.save(originalTicket);

            // 2. Issue new ticket to buyer
            Ticket newTicket = new Ticket();
            newTicket.setTicketCode(TicketService.generateTicketCode());
            newTicket.setReservation(originalTicket.getReservation());
            newTicket.setUser(buyer);
            newTicket.setEvent(originalTicket.getEvent());
            newTicket.setTier(originalTicket.getTier());
            newTicket.setSeat(originalTicket.getSeat());
            newTicket.setStatus(TicketStatus.VALID);
            newTicket.setTierName(originalTicket.getTierName());
            newTicket.setSeatLabel(originalTicket.getSeatLabel());
            newTicket.setPrice(listing.getAskingPrice());
            newTicket.setCurrency(listing.getCurrency());
            newTicket.setIssuedAt(Instant.now());

            // Generate new QR code data
            String qrData = "TICKET:" + newTicket.getTicketCode() + "|EVENT:" + originalTicket.getEvent().getId()
                    + "|USER:" + buyer.getId();
            newTicket.setQrCodeData(qrData);
            ticketRepository.save(newTicket);

            // 3. Complete the sale on the listing
            listing.completeSale(newTicket);
            resaleListingRepository.save(listing);

            log.info("Resale completed: listing={}, seller={}, buyer={}, price=${}",
                    listingId, listing.getSeller().getId(), buyer.getId(), listing.getAskingPrice());

            // 4. Send emails
            sendResaleEmails(listing, newTicket);

            return BookingMapper.toResaleListingResponse(listing);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BookingException("Transaction interrupted", HttpStatus.SERVICE_UNAVAILABLE);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    // === Cancel listing ===

    @Transactional
    public ResaleListingResponse cancelListing(UUID listingId, User user) {
        ResaleListing listing = resaleListingRepository.findByIdWithDetails(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("ResaleListing", "id", listingId));

        if (!listing.getSeller().getId().equals(user.getId())) {
            throw new BookingException("Only the seller can cancel the listing", HttpStatus.FORBIDDEN);
        }

        listing.cancel();
        resaleListingRepository.save(listing);

        log.info("Resale listing {} cancelled by seller {}", listingId, user.getId());
        return BookingMapper.toResaleListingResponse(listing);
    }

    // === Browse marketplace ===

    @Transactional(readOnly = true)
    public Page<ResaleListingResponse> getMarketplaceListings(UUID eventId, Pageable pageable) {
        return resaleListingRepository
                .findByEventIdAndStatus(eventId, ResaleStatus.LISTED, pageable)
                .map(BookingMapper::toResaleListingResponse);
    }

    @Transactional(readOnly = true)
    public Page<ResaleListingResponse> getAllMarketplaceListings(Pageable pageable) {
        return resaleListingRepository
                .findAllActiveListings(ResaleStatus.LISTED, pageable)
                .map(BookingMapper::toResaleListingResponse);
    }

    @Transactional(readOnly = true)
    public Page<ResaleListingResponse> getMyListings(UUID userId, Pageable pageable) {
        return resaleListingRepository
                .findBySellerIdOrderByCreatedAtDesc(userId, pageable)
                .map(BookingMapper::toResaleListingResponse);
    }

    @Transactional(readOnly = true)
    public ResaleListingResponse getListingDetails(UUID listingId) {
        ResaleListing listing = resaleListingRepository.findByIdWithDetails(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("ResaleListing", "id", listingId));
        return BookingMapper.toResaleListingResponse(listing);
    }

    // === Scheduled: Release expired locks & expire old listings ===

    @Scheduled(fixedRate = 60_000) // Every minute
    @Transactional
    public void processExpiredLocks() {
        List<ResaleListing> expiredLocks = resaleListingRepository.findExpiredLocks(Instant.now());
        for (ResaleListing listing : expiredLocks) {
            listing.releaseLock();
            resaleListingRepository.save(listing);
            log.info("Released expired lock on listing {}", listing.getId());
        }
        if (!expiredLocks.isEmpty()) {
            log.info("Released {} expired resale locks", expiredLocks.size());
        }
    }

    @Scheduled(fixedRate = 3_600_000) // Every hour
    @Transactional
    public void expireOldListings() {
        List<ResaleListing> pastEventListings = resaleListingRepository.findListingsForPastEvents(
                Instant.now(), List.of(ResaleStatus.LISTED, ResaleStatus.LOCKED));
        for (ResaleListing listing : pastEventListings) {
            listing.expire();
            resaleListingRepository.save(listing);
        }
        if (!pastEventListings.isEmpty()) {
            log.info("Expired {} resale listings for past events", pastEventListings.size());
        }
    }

    // === Helpers ===

    private void sendResaleEmails(ResaleListing listing, Ticket newTicket) {
        try {
            // Email to buyer
            emailService.sendPlainEmail(
                    listing.getBuyer().getEmail(),
                    "🎫 Resale Ticket Purchased Successfully",
                    String.format(
                            "Hi %s,\n\nYou've successfully purchased a resale ticket!\n\n" +
                            "Event: %s\nTier: %s\nSeat: %s\nPrice: $%s %s\n" +
                            "Ticket Code: %s\n\nYour new QR code is available in the app.\n\nEnjoy the event!",
                            listing.getBuyer().getFirstName(),
                            listing.getEvent().getName(),
                            newTicket.getTierName(),
                            newTicket.getSeatLabel() != null ? newTicket.getSeatLabel() : "General Admission",
                            listing.getAskingPrice().toPlainString(),
                            listing.getCurrency(),
                            newTicket.getTicketCode()
                    )
            );

            // Email to seller
            emailService.sendPlainEmail(
                    listing.getSeller().getEmail(),
                    "💰 Your Ticket Has Been Sold!",
                    String.format(
                            "Hi %s,\n\nYour ticket for %s has been sold!\n\n" +
                            "Sale Price: $%s %s\nPlatform Fee: $%s\nYour Payout: $%s %s\n\n" +
                            "The payout will be processed within 5-10 business days.",
                            listing.getSeller().getFirstName(),
                            listing.getEvent().getName(),
                            listing.getAskingPrice().toPlainString(),
                            listing.getCurrency(),
                            listing.getPlatformFeeAmount().toPlainString(),
                            listing.getSellerPayout().toPlainString(),
                            listing.getCurrency()
                    )
            );
        } catch (Exception e) {
            log.error("Failed to send resale emails for listing {}: {}", listing.getId(), e.getMessage());
        }
    }
}
