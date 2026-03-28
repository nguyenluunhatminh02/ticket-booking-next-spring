package com.minh.ticket_booking.booking.controller;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.booking.dto.request.ApplyCouponRequest;
import com.minh.ticket_booking.booking.dto.request.CreateCouponRequest;
import com.minh.ticket_booking.booking.dto.response.ApplyCouponResponse;
import com.minh.ticket_booking.booking.dto.response.CouponResponse;
import com.minh.ticket_booking.booking.service.CouponService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    // ==================== ADMIN ENDPOINTS ====================

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CouponResponse> createCoupon(
            @Valid @RequestBody CreateCouponRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        User admin = new User();
        admin.setId(principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(couponService.createCoupon(request, admin));
    }

    @PutMapping("/{couponId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CouponResponse> updateCoupon(
            @PathVariable UUID couponId,
            @Valid @RequestBody CreateCouponRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        User admin = new User();
        admin.setId(principal.getId());
        return ResponseEntity.ok(couponService.updateCoupon(couponId, request, admin));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<CouponResponse>> listCoupons(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(couponService.listCoupons(pageable));
    }

    @GetMapping("/{couponId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CouponResponse> getCoupon(@PathVariable UUID couponId) {
        return ResponseEntity.ok(couponService.getCoupon(couponId));
    }

    @PostMapping("/{couponId}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivateCoupon(@PathVariable UUID couponId) {
        couponService.deactivateCoupon(couponId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{couponId}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> activateCoupon(@PathVariable UUID couponId) {
        couponService.activateCoupon(couponId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{couponId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteCoupon(@PathVariable UUID couponId) {
        couponService.deleteCoupon(couponId);
        return ResponseEntity.noContent().build();
    }

    // ==================== USER ENDPOINTS ====================

    @PostMapping("/validate")
    public ResponseEntity<ApplyCouponResponse> validateCoupon(
            @Valid @RequestBody ApplyCouponRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(couponService.validateCoupon(
                request.getCouponCode(), request.getReservationId(), principal.getId()));
    }

    @PostMapping("/apply")
    public ResponseEntity<ApplyCouponResponse> applyCoupon(
            @Valid @RequestBody ApplyCouponRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(couponService.applyCoupon(
                request.getCouponCode(), request.getReservationId(), principal.getId()));
    }

    @DeleteMapping("/remove/{reservationId}")
    public ResponseEntity<Void> removeCoupon(
            @PathVariable UUID reservationId,
            @AuthenticationPrincipal UserPrincipal principal) {
        couponService.removeCoupon(reservationId, principal.getId());
        return ResponseEntity.noContent().build();
    }
}
