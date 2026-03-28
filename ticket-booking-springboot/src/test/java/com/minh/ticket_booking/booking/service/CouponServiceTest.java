package com.minh.ticket_booking.booking.service;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.exception.ResourceNotFoundException;
import com.minh.ticket_booking.booking.dto.request.CreateCouponRequest;
import com.minh.ticket_booking.booking.dto.response.ApplyCouponResponse;
import com.minh.ticket_booking.booking.dto.response.CouponResponse;
import com.minh.ticket_booking.booking.entity.*;
import com.minh.ticket_booking.booking.entity.enums.*;
import com.minh.ticket_booking.booking.exception.BookingException;
import com.minh.ticket_booking.booking.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponServiceTest {

    @Mock private CouponRepository couponRepository;
    @Mock private CouponUsageRepository couponUsageRepository;
    @Mock private ReservationRepository reservationRepository;
    @Mock private EventRepository eventRepository;

    @InjectMocks private CouponService couponService;

    private User testAdmin;
    private User testUser;
    private Event testEvent;
    private Reservation testReservation;
    private Coupon testCoupon;

    @BeforeEach
    void setUp() {
        testAdmin = new User();
        testAdmin.setId(UUID.randomUUID());

        testUser = new User();
        testUser.setId(UUID.randomUUID());

        testEvent = Event.builder()
                .id(UUID.randomUUID())
                .name("Test Concert")
                .status(EventStatus.ON_SALE)
                .build();

        testReservation = Reservation.builder()
                .id(UUID.randomUUID())
                .user(testUser)
                .event(testEvent)
                .status(ReservationStatus.PENDING)
                .totalAmount(new BigDecimal("100.00"))
                .discountAmount(BigDecimal.ZERO)
                .currency("USD")
                .ticketCount(2)
                .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                .build();

        testCoupon = Coupon.builder()
                .id(UUID.randomUUID())
                .code("SUMMER20")
                .description("Summer 20% off")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("20"))
                .currency("USD")
                .maxUses(100)
                .currentUses(0)
                .maxUsesPerUser(1)
                .active(true)
                .validFrom(Instant.now().minus(1, ChronoUnit.DAYS))
                .validUntil(Instant.now().plus(30, ChronoUnit.DAYS))
                .createdBy(testAdmin)
                .build();
    }

    // ==================== CREATE COUPON ====================

    @Nested
    @DisplayName("Create Coupon")
    class CreateCoupon {

        @Test
        @DisplayName("Should create percentage coupon successfully")
        void shouldCreatePercentageCoupon() {
            CreateCouponRequest request = CreateCouponRequest.builder()
                    .code("SAVE10")
                    .description("10% off")
                    .discountType(DiscountType.PERCENTAGE)
                    .discountValue(new BigDecimal("10"))
                    .maxUses(50)
                    .maxUsesPerUser(1)
                    .build();

            when(couponRepository.existsByCodeIgnoreCase("SAVE10")).thenReturn(false);
            when(couponRepository.save(any(Coupon.class))).thenAnswer(inv -> {
                Coupon c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            CouponResponse response = couponService.createCoupon(request, testAdmin);

            assertThat(response.getCode()).isEqualTo("SAVE10");
            assertThat(response.getDiscountType()).isEqualTo(DiscountType.PERCENTAGE);
            assertThat(response.getDiscountValue()).isEqualByComparingTo("10");
            verify(couponRepository).save(any(Coupon.class));
        }

        @Test
        @DisplayName("Should create fixed amount coupon successfully")
        void shouldCreateFixedAmountCoupon() {
            CreateCouponRequest request = CreateCouponRequest.builder()
                    .code("FLAT5")
                    .discountType(DiscountType.FIXED_AMOUNT)
                    .discountValue(new BigDecimal("5.00"))
                    .build();

            when(couponRepository.existsByCodeIgnoreCase("FLAT5")).thenReturn(false);
            when(couponRepository.save(any(Coupon.class))).thenAnswer(inv -> {
                Coupon c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            CouponResponse response = couponService.createCoupon(request, testAdmin);

            assertThat(response.getCode()).isEqualTo("FLAT5");
            assertThat(response.getDiscountType()).isEqualTo(DiscountType.FIXED_AMOUNT);
        }

        @Test
        @DisplayName("Should reject duplicate coupon code")
        void shouldRejectDuplicateCode() {
            CreateCouponRequest request = CreateCouponRequest.builder()
                    .code("SUMMER20")
                    .discountType(DiscountType.PERCENTAGE)
                    .discountValue(new BigDecimal("20"))
                    .build();

            when(couponRepository.existsByCodeIgnoreCase("SUMMER20")).thenReturn(true);

            assertThatThrownBy(() -> couponService.createCoupon(request, testAdmin))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("already exists");
        }

        @Test
        @DisplayName("Should reject percentage over 100%")
        void shouldRejectPercentageOver100() {
            CreateCouponRequest request = CreateCouponRequest.builder()
                    .code("TOOMUCH")
                    .discountType(DiscountType.PERCENTAGE)
                    .discountValue(new BigDecimal("150"))
                    .build();

            when(couponRepository.existsByCodeIgnoreCase("TOOMUCH")).thenReturn(false);

            assertThatThrownBy(() -> couponService.createCoupon(request, testAdmin))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("exceed 100%");
        }

        @Test
        @DisplayName("Should create coupon with event restriction")
        void shouldCreateWithEventRestriction() {
            CreateCouponRequest request = CreateCouponRequest.builder()
                    .code("EVENTONLY")
                    .discountType(DiscountType.PERCENTAGE)
                    .discountValue(new BigDecimal("15"))
                    .eventId(testEvent.getId())
                    .build();

            when(couponRepository.existsByCodeIgnoreCase("EVENTONLY")).thenReturn(false);
            when(eventRepository.findById(testEvent.getId())).thenReturn(Optional.of(testEvent));
            when(couponRepository.save(any(Coupon.class))).thenAnswer(inv -> {
                Coupon c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            CouponResponse response = couponService.createCoupon(request, testAdmin);

            assertThat(response.getEventId()).isEqualTo(testEvent.getId());
            assertThat(response.getEventName()).isEqualTo("Test Concert");
        }
    }

    // ==================== VALIDATE COUPON ====================

    @Nested
    @DisplayName("Validate Coupon")
    class ValidateCoupon {

        @Test
        @DisplayName("Should validate percentage coupon and preview discount")
        void shouldValidatePercentageCoupon() {
            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), testUser.getId())).thenReturn(0L);
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));

            ApplyCouponResponse response = couponService.validateCoupon("SUMMER20", testReservation.getId(), testUser.getId());

            assertThat(response.getDiscountAmount()).isEqualByComparingTo("20.00");
            assertThat(response.getFinalAmount()).isEqualByComparingTo("80.00");
            assertThat(response.getOriginalAmount()).isEqualByComparingTo("100.00");
            assertThat(response.getCouponCode()).isEqualTo("SUMMER20");
        }

        @Test
        @DisplayName("Should reject invalid coupon code")
        void shouldRejectInvalidCode() {
            when(couponRepository.findByCodeIgnoreCase("INVALID")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> couponService.validateCoupon("INVALID", testReservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Invalid coupon code");
        }

        @Test
        @DisplayName("Should reject expired coupon")
        void shouldRejectExpiredCoupon() {
            testCoupon.setValidUntil(Instant.now().minus(1, ChronoUnit.DAYS));

            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));

            assertThatThrownBy(() -> couponService.validateCoupon("SUMMER20", testReservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("no longer valid");
        }

        @Test
        @DisplayName("Should reject when user exceeded usage limit")
        void shouldRejectExceededUsageLimit() {
            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), testUser.getId())).thenReturn(1L);

            assertThatThrownBy(() -> couponService.validateCoupon("SUMMER20", testReservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("maximum number of times");
        }

        @Test
        @DisplayName("Should reject coupon for wrong event")
        void shouldRejectWrongEvent() {
            Event otherEvent = Event.builder().id(UUID.randomUUID()).name("Other Concert").build();
            testCoupon.setEvent(otherEvent);

            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), testUser.getId())).thenReturn(0L);
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));

            assertThatThrownBy(() -> couponService.validateCoupon("SUMMER20", testReservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("not valid for this event");
        }

        @Test
        @DisplayName("Should reject when below minimum purchase amount")
        void shouldRejectBelowMinPurchase() {
            testCoupon.setMinPurchaseAmount(new BigDecimal("200.00"));

            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), testUser.getId())).thenReturn(0L);
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));

            assertThatThrownBy(() -> couponService.validateCoupon("SUMMER20", testReservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Minimum purchase amount");
        }

        @Test
        @DisplayName("Should cap percentage discount at maxDiscountAmount")
        void shouldCapPercentageDiscount() {
            testCoupon.setDiscountValue(new BigDecimal("50")); // 50% of 100 = 50
            testCoupon.setMaxDiscountAmount(new BigDecimal("15.00")); // capped at 15

            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), testUser.getId())).thenReturn(0L);
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));

            ApplyCouponResponse response = couponService.validateCoupon("SUMMER20", testReservation.getId(), testUser.getId());

            assertThat(response.getDiscountAmount()).isEqualByComparingTo("15.00");
            assertThat(response.getFinalAmount()).isEqualByComparingTo("85.00");
        }
    }

    // ==================== APPLY COUPON ====================

    @Nested
    @DisplayName("Apply Coupon")
    class ApplyCoupon {

        @Test
        @DisplayName("Should apply coupon to reservation")
        void shouldApplyCoupon() {
            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), testUser.getId())).thenReturn(0L);
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));
            when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(couponRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(couponUsageRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            ApplyCouponResponse response = couponService.applyCoupon("SUMMER20", testReservation.getId(), testUser.getId());

            assertThat(response.getDiscountAmount()).isEqualByComparingTo("20.00");
            assertThat(response.getFinalAmount()).isEqualByComparingTo("80.00");
            assertThat(testReservation.getCoupon()).isEqualTo(testCoupon);
            assertThat(testReservation.getDiscountAmount()).isEqualByComparingTo("20.00");
            assertThat(testCoupon.getCurrentUses()).isEqualTo(1);
            verify(couponUsageRepository).save(any(CouponUsage.class));
        }

        @Test
        @DisplayName("Should reject apply to non-PENDING reservation")
        void shouldRejectNonPendingReservation() {
            testReservation.setStatus(ReservationStatus.CONFIRMED);

            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), testUser.getId())).thenReturn(0L);
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));

            assertThatThrownBy(() -> couponService.applyCoupon("SUMMER20", testReservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("PENDING");
        }

        @Test
        @DisplayName("Should reject apply from unauthorized user")
        void shouldRejectUnauthorizedUser() {
            UUID otherUserId = UUID.randomUUID();

            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), otherUserId)).thenReturn(0L);
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));

            assertThatThrownBy(() -> couponService.applyCoupon("SUMMER20", testReservation.getId(), otherUserId))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Not authorized");
        }

        @Test
        @DisplayName("Should switch coupon when applying a new one")
        void shouldSwitchCoupon() {
            // Already has an old coupon
            Coupon oldCoupon = Coupon.builder()
                    .id(UUID.randomUUID())
                    .code("OLD10")
                    .discountType(DiscountType.PERCENTAGE)
                    .discountValue(new BigDecimal("10"))
                    .currentUses(1)
                    .maxUsesPerUser(1)
                    .active(true)
                    .validFrom(Instant.now().minus(1, ChronoUnit.DAYS))
                    .build();
            testReservation.setCoupon(oldCoupon);
            testReservation.setDiscountAmount(new BigDecimal("10.00"));

            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), testUser.getId())).thenReturn(0L);
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));
            when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(couponRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(couponUsageRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(couponUsageRepository.findByReservationId(testReservation.getId())).thenReturn(List.of());

            ApplyCouponResponse response = couponService.applyCoupon("SUMMER20", testReservation.getId(), testUser.getId());

            assertThat(response.getCouponCode()).isEqualTo("SUMMER20");
            // Old coupon decremented
            assertThat(oldCoupon.getCurrentUses()).isEqualTo(0);
        }

        @Test
        @DisplayName("Should apply fixed amount coupon")
        void shouldApplyFixedAmountCoupon() {
            testCoupon.setDiscountType(DiscountType.FIXED_AMOUNT);
            testCoupon.setDiscountValue(new BigDecimal("25.00"));

            when(couponRepository.findByCodeIgnoreCase("SUMMER20")).thenReturn(Optional.of(testCoupon));
            when(couponUsageRepository.countByCouponIdAndUserId(testCoupon.getId(), testUser.getId())).thenReturn(0L);
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));
            when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(couponRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(couponUsageRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            ApplyCouponResponse response = couponService.applyCoupon("SUMMER20", testReservation.getId(), testUser.getId());

            assertThat(response.getDiscountAmount()).isEqualByComparingTo("25.00");
            assertThat(response.getFinalAmount()).isEqualByComparingTo("75.00");
        }
    }

    // ==================== REMOVE COUPON ====================

    @Nested
    @DisplayName("Remove Coupon")
    class RemoveCoupon {

        @Test
        @DisplayName("Should remove coupon from reservation")
        void shouldRemoveCoupon() {
            testReservation.setCoupon(testCoupon);
            testReservation.setDiscountAmount(new BigDecimal("20.00"));
            testCoupon.setCurrentUses(1);

            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));
            when(couponRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(couponUsageRepository.findByReservationId(testReservation.getId())).thenReturn(List.of());

            couponService.removeCoupon(testReservation.getId(), testUser.getId());

            assertThat(testReservation.getCoupon()).isNull();
            assertThat(testReservation.getDiscountAmount()).isEqualByComparingTo("0");
            assertThat(testCoupon.getCurrentUses()).isEqualTo(0);
        }

        @Test
        @DisplayName("Should reject removing when no coupon applied")
        void shouldRejectWhenNoCouponApplied() {
            when(reservationRepository.findByIdWithDetails(testReservation.getId())).thenReturn(Optional.of(testReservation));

            assertThatThrownBy(() -> couponService.removeCoupon(testReservation.getId(), testUser.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("No coupon applied");
        }
    }

    // ==================== ADMIN OPS ====================

    @Nested
    @DisplayName("Admin Operations")
    class AdminOps {

        @Test
        @DisplayName("Should list all coupons with pagination")
        void shouldListCoupons() {
            Page<Coupon> page = new PageImpl<>(List.of(testCoupon));
            when(couponRepository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(page);

            Page<CouponResponse> result = couponService.listCoupons(Pageable.unpaged());

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().getFirst().getCode()).isEqualTo("SUMMER20");
        }

        @Test
        @DisplayName("Should deactivate coupon")
        void shouldDeactivateCoupon() {
            when(couponRepository.findById(testCoupon.getId())).thenReturn(Optional.of(testCoupon));
            when(couponRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            couponService.deactivateCoupon(testCoupon.getId());

            assertThat(testCoupon.getActive()).isFalse();
        }

        @Test
        @DisplayName("Should activate coupon")
        void shouldActivateCoupon() {
            testCoupon.setActive(false);
            when(couponRepository.findById(testCoupon.getId())).thenReturn(Optional.of(testCoupon));
            when(couponRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            couponService.activateCoupon(testCoupon.getId());

            assertThat(testCoupon.getActive()).isTrue();
        }

        @Test
        @DisplayName("Should delete unused coupon")
        void shouldDeleteUnusedCoupon() {
            when(couponRepository.findById(testCoupon.getId())).thenReturn(Optional.of(testCoupon));

            couponService.deleteCoupon(testCoupon.getId());

            verify(couponRepository).delete(testCoupon);
        }

        @Test
        @DisplayName("Should reject deleting used coupon")
        void shouldRejectDeletingUsedCoupon() {
            testCoupon.setCurrentUses(5);
            when(couponRepository.findById(testCoupon.getId())).thenReturn(Optional.of(testCoupon));

            assertThatThrownBy(() -> couponService.deleteCoupon(testCoupon.getId()))
                    .isInstanceOf(BookingException.class)
                    .hasMessageContaining("Deactivate");
        }
    }

    // ==================== COUPON ENTITY LOGIC ====================

    @Nested
    @DisplayName("Coupon Entity Logic")
    class CouponEntityLogic {

        @Test
        @DisplayName("Should calculate percentage discount correctly")
        void shouldCalculatePercentageDiscount() {
            BigDecimal discount = testCoupon.calculateDiscount(new BigDecimal("100.00"));
            assertThat(discount).isEqualByComparingTo("20.00");
        }

        @Test
        @DisplayName("Should calculate fixed amount discount")
        void shouldCalculateFixedDiscount() {
            testCoupon.setDiscountType(DiscountType.FIXED_AMOUNT);
            testCoupon.setDiscountValue(new BigDecimal("15.00"));

            BigDecimal discount = testCoupon.calculateDiscount(new BigDecimal("100.00"));
            assertThat(discount).isEqualByComparingTo("15.00");
        }

        @Test
        @DisplayName("Should cap discount at cart total")
        void shouldCapDiscountAtCartTotal() {
            testCoupon.setDiscountType(DiscountType.FIXED_AMOUNT);
            testCoupon.setDiscountValue(new BigDecimal("150.00"));

            BigDecimal discount = testCoupon.calculateDiscount(new BigDecimal("100.00"));
            assertThat(discount).isEqualByComparingTo("100.00"); // cannot exceed cart
        }

        @Test
        @DisplayName("Should respect maxDiscountAmount cap")
        void shouldRespectMaxDiscountAmount() {
            testCoupon.setDiscountValue(new BigDecimal("80")); // 80% of 100 = 80
            testCoupon.setMaxDiscountAmount(new BigDecimal("30.00"));

            BigDecimal discount = testCoupon.calculateDiscount(new BigDecimal("100.00"));
            assertThat(discount).isEqualByComparingTo("30.00");
        }

        @Test
        @DisplayName("Should validate coupon is invalid when inactive")
        void shouldBeInvalidWhenInactive() {
            testCoupon.setActive(false);
            assertThat(testCoupon.isValid()).isFalse();
        }

        @Test
        @DisplayName("Should validate coupon is invalid when expired")
        void shouldBeInvalidWhenExpired() {
            testCoupon.setValidUntil(Instant.now().minus(1, ChronoUnit.HOURS));
            assertThat(testCoupon.isValid()).isFalse();
        }

        @Test
        @DisplayName("Should validate coupon is invalid when not yet started")
        void shouldBeInvalidWhenNotStarted() {
            testCoupon.setValidFrom(Instant.now().plus(1, ChronoUnit.DAYS));
            assertThat(testCoupon.isValid()).isFalse();
        }

        @Test
        @DisplayName("Should validate coupon is invalid when max uses reached")
        void shouldBeInvalidWhenMaxUsesReached() {
            testCoupon.setMaxUses(10);
            testCoupon.setCurrentUses(10);
            assertThat(testCoupon.isValid()).isFalse();
        }
    }
}
