package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.request.CreateCouponRequest;
import com.minh.ticket_booking.booking.dto.response.ApplyCouponResponse;
import com.minh.ticket_booking.booking.dto.response.CouponResponse;
import com.minh.ticket_booking.booking.entity.Coupon;
import com.minh.ticket_booking.booking.entity.CouponUsage;
import com.minh.ticket_booking.booking.entity.Event;
import com.minh.ticket_booking.booking.entity.Reservation;
import com.minh.ticket_booking.booking.entity.enums.ReservationStatus;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.repository.CouponRepository;
import com.minh.ticket_booking.booking.repository.CouponUsageRepository;
import com.minh.ticket_booking.booking.repository.EventRepository;
import com.minh.ticket_booking.booking.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CouponService {

    private final CouponRepository couponRepository;
    private final CouponUsageRepository couponUsageRepository;
    private final ReservationRepository reservationRepository;
    private final EventRepository eventRepository;

    // ==================== ADMIN OPERATIONS ====================

    @Transactional
    public CouponResponse createCoupon(CreateCouponRequest request, User admin) {
        // Normalize code to uppercase
        String code = request.getCode().toUpperCase().trim();

        if (couponRepository.existsByCodeIgnoreCase(code)) {
            throw new BookingException("Coupon code '" + code + "' already exists", HttpStatus.CONFLICT);
        }

        // Validate percentage range
        if (request.getDiscountType() == com.minh.ticket_booking.booking.entity.enums.DiscountType.PERCENTAGE) {
            if (request.getDiscountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
                throw new BookingException("Percentage discount cannot exceed 100%", HttpStatus.BAD_REQUEST);
            }
        }

        Event event = null;
        if (request.getEventId() != null) {
            event = eventRepository.findById(request.getEventId())
                    .orElseThrow(() -> new ResourceNotFoundException("Event", "id", request.getEventId()));
        }

        Coupon coupon = Coupon.builder()
                .code(code)
                .description(request.getDescription())
                .discountType(request.getDiscountType())
                .discountValue(request.getDiscountValue())
                .currency(request.getCurrency() != null ? request.getCurrency() : "USD")
                .maxUses(request.getMaxUses())
                .maxUsesPerUser(request.getMaxUsesPerUser() != null ? request.getMaxUsesPerUser() : 1)
                .minPurchaseAmount(request.getMinPurchaseAmount())
                .maxDiscountAmount(request.getMaxDiscountAmount())
                .event(event)
                .validFrom(request.getValidFrom() != null ? request.getValidFrom() : Instant.now())
                .validUntil(request.getValidUntil())
                .active(true)
                .createdBy(admin)
                .build();

        coupon = couponRepository.save(coupon);
        log.info("Coupon created: {} by admin {}", code, admin.getId());
        return toCouponResponse(coupon);
    }

    @Transactional
    public CouponResponse updateCoupon(UUID couponId, CreateCouponRequest request, User admin) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon", "id", couponId));

        if (request.getDescription() != null) coupon.setDescription(request.getDescription());
        if (request.getDiscountType() != null) coupon.setDiscountType(request.getDiscountType());
        if (request.getDiscountValue() != null) coupon.setDiscountValue(request.getDiscountValue());
        if (request.getCurrency() != null) coupon.setCurrency(request.getCurrency());
        if (request.getMaxUses() != null) coupon.setMaxUses(request.getMaxUses());
        if (request.getMaxUsesPerUser() != null) coupon.setMaxUsesPerUser(request.getMaxUsesPerUser());
        if (request.getMinPurchaseAmount() != null) coupon.setMinPurchaseAmount(request.getMinPurchaseAmount());
        if (request.getMaxDiscountAmount() != null) coupon.setMaxDiscountAmount(request.getMaxDiscountAmount());
        if (request.getValidFrom() != null) coupon.setValidFrom(request.getValidFrom());
        if (request.getValidUntil() != null) coupon.setValidUntil(request.getValidUntil());

        if (request.getEventId() != null) {
            Event event = eventRepository.findById(request.getEventId())
                    .orElseThrow(() -> new ResourceNotFoundException("Event", "id", request.getEventId()));
            coupon.setEvent(event);
        }

        coupon = couponRepository.save(coupon);
        log.info("Coupon updated: {} by admin {}", coupon.getCode(), admin.getId());
        return toCouponResponse(coupon);
    }

    @Transactional
    public void deactivateCoupon(UUID couponId) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon", "id", couponId));
        coupon.setActive(false);
        couponRepository.save(coupon);
        log.info("Coupon deactivated: {}", coupon.getCode());
    }

    @Transactional
    public void activateCoupon(UUID couponId) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon", "id", couponId));
        coupon.setActive(true);
        couponRepository.save(coupon);
        log.info("Coupon activated: {}", coupon.getCode());
    }

    @Transactional(readOnly = true)
    public Page<CouponResponse> listCoupons(Pageable pageable) {
        return couponRepository.findAllByOrderByCreatedAtDesc(pageable)
                .map(this::toCouponResponse);
    }

    @Transactional(readOnly = true)
    public CouponResponse getCoupon(UUID couponId) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon", "id", couponId));
        return toCouponResponse(coupon);
    }

    @Transactional
    public void deleteCoupon(UUID couponId) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon", "id", couponId));
        if (coupon.getCurrentUses() > 0) {
            throw new BookingException("Cannot delete coupon that has been used. Deactivate it instead.", HttpStatus.CONFLICT);
        }
        couponRepository.delete(coupon);
        log.info("Coupon deleted: {}", coupon.getCode());
    }

    // ==================== USER OPERATIONS ====================

    /**
     * Validate a coupon code for a specific reservation (preview — does NOT apply it).
     */
    @Transactional(readOnly = true)
    public ApplyCouponResponse validateCoupon(String couponCode, UUID reservationId, UUID userId) {
        Coupon coupon = findAndValidateCoupon(couponCode, reservationId, userId);

        Reservation reservation = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", "id", reservationId));

        BigDecimal discount = coupon.calculateDiscount(reservation.getTotalAmount());
        BigDecimal finalAmount = reservation.getTotalAmount().subtract(discount);

        return ApplyCouponResponse.builder()
                .couponCode(coupon.getCode())
                .description(coupon.getDescription())
                .discountType(coupon.getDiscountType().name())
                .discountValue(coupon.getDiscountValue())
                .discountAmount(discount)
                .originalAmount(reservation.getTotalAmount())
                .finalAmount(finalAmount)
                .currency(reservation.getCurrency())
                .message("Coupon is valid! You save $" + discount.toPlainString())
                .build();
    }

    /**
     * Apply a coupon code to a reservation (persists the discount).
     */
    @Transactional
    public ApplyCouponResponse applyCoupon(String couponCode, UUID reservationId, UUID userId) {
        Coupon coupon = findAndValidateCoupon(couponCode, reservationId, userId);

        Reservation reservation = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", "id", reservationId));

        if (!reservation.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized to modify this reservation", HttpStatus.FORBIDDEN);
        }

        if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new BookingException("Can only apply coupons to PENDING reservations", HttpStatus.BAD_REQUEST);
        }

        // Remove existing coupon if switching
        if (reservation.getCoupon() != null) {
            removeCouponFromReservation(reservation);
        }

        BigDecimal discount = coupon.calculateDiscount(reservation.getTotalAmount());
        BigDecimal finalAmount = reservation.getTotalAmount().subtract(discount);

        // Update reservation
        reservation.setCoupon(coupon);
        reservation.setDiscountAmount(discount);
        reservationRepository.save(reservation);

        // Record usage
        coupon.incrementUsage();
        couponRepository.save(coupon);

        CouponUsage usage = CouponUsage.builder()
                .coupon(coupon)
                .user(reservation.getUser())
                .reservation(reservation)
                .discountAmount(discount)
                .build();
        couponUsageRepository.save(usage);

        log.info("Coupon {} applied to reservation {} — discount: {} {}", coupon.getCode(),
                reservationId, discount, reservation.getCurrency());

        return ApplyCouponResponse.builder()
                .couponCode(coupon.getCode())
                .description(coupon.getDescription())
                .discountType(coupon.getDiscountType().name())
                .discountValue(coupon.getDiscountValue())
                .discountAmount(discount)
                .originalAmount(reservation.getTotalAmount())
                .finalAmount(finalAmount)
                .currency(reservation.getCurrency())
                .message("Coupon applied! You save $" + discount.toPlainString())
                .build();
    }

    /**
     * Remove a coupon from a reservation.
     */
    @Transactional
    public void removeCoupon(UUID reservationId, UUID userId) {
        Reservation reservation = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", "id", reservationId));

        if (!reservation.getUser().getId().equals(userId)) {
            throw new BookingException("Not authorized to modify this reservation", HttpStatus.FORBIDDEN);
        }

        if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new BookingException("Can only remove coupons from PENDING reservations", HttpStatus.BAD_REQUEST);
        }

        if (reservation.getCoupon() == null) {
            throw new BookingException("No coupon applied to this reservation", HttpStatus.BAD_REQUEST);
        }

        removeCouponFromReservation(reservation);
    }

    // ==================== INTERNAL HELPERS ====================

    private Coupon findAndValidateCoupon(String couponCode, UUID reservationId, UUID userId) {
        Coupon coupon = couponRepository.findByCodeIgnoreCase(couponCode.trim())
                .orElseThrow(() -> new BookingException("Invalid coupon code", HttpStatus.NOT_FOUND));

        if (!coupon.isValid()) {
            throw new BookingException("This coupon is no longer valid", HttpStatus.BAD_REQUEST);
        }

        // Check per-user usage limit
        long userUsageCount = couponUsageRepository.countByCouponIdAndUserId(coupon.getId(), userId);
        if (coupon.getMaxUsesPerUser() != null && userUsageCount >= coupon.getMaxUsesPerUser()) {
            throw new BookingException("You have already used this coupon the maximum number of times", HttpStatus.BAD_REQUEST);
        }

        // Check event restriction
        Reservation reservation = reservationRepository.findByIdWithDetails(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", "id", reservationId));

        if (coupon.getEvent() != null && !coupon.getEvent().getId().equals(reservation.getEvent().getId())) {
            throw new BookingException("This coupon is not valid for this event", HttpStatus.BAD_REQUEST);
        }

        // Check minimum purchase amount
        if (coupon.getMinPurchaseAmount() != null &&
                reservation.getTotalAmount().compareTo(coupon.getMinPurchaseAmount()) < 0) {
            throw new BookingException("Minimum purchase amount of $" + coupon.getMinPurchaseAmount().toPlainString()
                    + " required to use this coupon", HttpStatus.BAD_REQUEST);
        }

        return coupon;
    }

    private void removeCouponFromReservation(Reservation reservation) {
        Coupon oldCoupon = reservation.getCoupon();

        // Decrement usage
        oldCoupon.decrementUsage();
        couponRepository.save(oldCoupon);

        // Remove usage records for this reservation
        couponUsageRepository.findByReservationId(reservation.getId())
                .forEach(couponUsageRepository::delete);

        // Reset reservation coupon fields
        reservation.setCoupon(null);
        reservation.setDiscountAmount(BigDecimal.ZERO);
        reservationRepository.save(reservation);

        log.info("Coupon {} removed from reservation {}", oldCoupon.getCode(), reservation.getId());
    }

    public CouponResponse toCouponResponse(Coupon coupon) {
        return CouponResponse.builder()
                .id(coupon.getId())
                .code(coupon.getCode())
                .description(coupon.getDescription())
                .discountType(coupon.getDiscountType())
                .discountValue(coupon.getDiscountValue())
                .currency(coupon.getCurrency())
                .maxUses(coupon.getMaxUses())
                .currentUses(coupon.getCurrentUses())
                .maxUsesPerUser(coupon.getMaxUsesPerUser())
                .minPurchaseAmount(coupon.getMinPurchaseAmount())
                .maxDiscountAmount(coupon.getMaxDiscountAmount())
                .eventId(coupon.getEvent() != null ? coupon.getEvent().getId() : null)
                .eventName(coupon.getEvent() != null ? coupon.getEvent().getName() : null)
                .validFrom(coupon.getValidFrom())
                .validUntil(coupon.getValidUntil())
                .active(coupon.getActive())
                .createdAt(coupon.getCreatedAt())
                .build();
    }
}
