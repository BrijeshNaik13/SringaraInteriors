package com.shringara.interiors.service;

import com.shringara.interiors.entity.Coupon;
import com.shringara.interiors.entity.CouponRedemption;
import com.shringara.interiors.entity.CouponRedemptionStatus;
import com.shringara.interiors.entity.DiscountType;
import com.shringara.interiors.repository.CouponRedemptionRepository;
import com.shringara.interiors.repository.CouponRepository;
import com.shringara.interiors.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CouponServiceTest {
    private CouponRepository coupons;
    private CouponRedemptionRepository redemptions;
    private CouponService service;

    @BeforeEach
    void setUp() {
        coupons = mock(CouponRepository.class);
        redemptions = mock(CouponRedemptionRepository.class);
        service = new CouponService(coupons, redemptions, mock(ProductRepository.class));
    }

    @Test
    void couponUsageLimitStillRejectsAReservationWhenAlreadyConsumed() {
        Coupon coupon = coupon(1);
        ReflectionTestUtils.setField(coupon, "id", 44L);
        when(coupons.findByCodeForUpdate("SAVE")).thenReturn(Optional.of(coupon));
        when(redemptions.countByCouponIdAndStatus(44L, CouponRedemptionStatus.REDEEMED)).thenReturn(1L);

        assertThrows(ResponseStatusException.class,
                () -> service.reserve(7L, "SAVE", 501L, new BigDecimal("1000.00")));

        verify(redemptions, never()).saveAndFlush(any());
    }

    @Test
    void expiredReservationForCapturedPaymentStillCountsAgainstUsageLimitsUntilOrderFinalizes() {
        Coupon coupon = coupon(1);
        ReflectionTestUtils.setField(coupon, "id", 44L);
        when(coupons.findByCodeForUpdate("SAVE")).thenReturn(Optional.of(coupon));
        when(redemptions.countActiveReservationsByCouponId(org.mockito.ArgumentMatchers.eq(44L),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(1L);

        assertThrows(ResponseStatusException.class,
                () -> service.reserve(7L, "SAVE", 502L, new BigDecimal("1000.00")));

        verify(redemptions, never()).saveAndFlush(any());
    }

    @Test
    void expiredCapturedReservationStillCountsAgainstPerCustomerLimit() {
        Coupon coupon = coupon(null);
        ReflectionTestUtils.setField(coupon, "id", 44L);
        when(coupons.findByCodeForUpdate("SAVE")).thenReturn(Optional.of(coupon));
        when(redemptions.countActiveReservationsByCouponId(org.mockito.ArgumentMatchers.eq(44L),
                org.mockito.ArgumentMatchers.any())).thenReturn(0L);
        when(redemptions.countActiveReservationsByCouponIdAndUserId(org.mockito.ArgumentMatchers.eq(44L),
                org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.any())).thenReturn(1L);

        assertThrows(ResponseStatusException.class,
                () -> service.reserve(7L, "SAVE", 503L, new BigDecimal("1000.00")));

        verify(redemptions, never()).saveAndFlush(any());
    }

    @Test
    void activeReservationCountsIncludeExpiredReservationsForSuccessfulPayments() throws Exception {
        Method globalCount = CouponRedemptionRepository.class.getMethod(
                "countActiveReservationsByCouponId", Long.class, Instant.class);
        Method customerCount = CouponRedemptionRepository.class.getMethod(
                "countActiveReservationsByCouponIdAndUserId", Long.class, Long.class, Instant.class);
        String globalSql = globalCount.getAnnotation(org.springframework.data.jpa.repository.Query.class).value();
        String customerSql = customerCount.getAnnotation(org.springframework.data.jpa.repository.Query.class).value();

        assertTrue(globalCount.getAnnotation(org.springframework.data.jpa.repository.Query.class).nativeQuery());
        assertTrue(customerCount.getAnnotation(org.springframework.data.jpa.repository.Query.class).nativeQuery());
        assertTrue(globalSql.contains("LEFT JOIN payments") && globalSql.contains("p.payment_status = 'SUCCESS'"));
        assertTrue(customerSql.contains("LEFT JOIN payments") && customerSql.contains("p.payment_status = 'SUCCESS'"));
        assertTrue(customerSql.contains("cr.user_id = :userId"));
    }

    @Test
    void reservedCouponIsConsumedOnlyWhenItIsAttachedToFinalizedOrder() {
        CouponRedemption redemption = redemption(501L, Instant.now().plusSeconds(1200));
        when(redemptions.findByPaymentId(501L)).thenReturn(Optional.of(redemption));

        assertEquals(CouponRedemptionStatus.RESERVED, redemption.getStatus());
        assertNull(redemption.getOrderId());

        service.attachOrder(501L, 801L);

        assertEquals(CouponRedemptionStatus.REDEEMED, redemption.getStatus());
        assertEquals(801L, redemption.getOrderId());
    }

    @Test
    void recoveryCanFinalizeTheOriginalReservationAfterItsReservationWindowExpires() {
        CouponRedemption redemption = redemption(501L, Instant.now().minusSeconds(1));
        when(redemptions.findByPaymentId(501L)).thenReturn(Optional.of(redemption));

        service.attachOrder(501L, 801L);

        assertEquals(CouponRedemptionStatus.REDEEMED, redemption.getStatus());
        assertEquals(801L, redemption.getOrderId());
    }

    @Test
    void duplicateOrderAttachmentKeepsTheSameRedemptionAndOrder() {
        CouponRedemption redemption = redemption(501L, Instant.now().plusSeconds(1200));
        when(redemptions.findByPaymentId(501L)).thenReturn(Optional.of(redemption));

        service.attachOrder(501L, 801L);
        service.attachOrder(501L, 801L);
        service.attachOrder(501L, 802L);

        assertEquals(CouponRedemptionStatus.REDEEMED, redemption.getStatus());
        assertEquals(801L, redemption.getOrderId());
        verify(redemptions, times(3)).findByPaymentId(501L);
    }

    @Test
    void recoveryAttachesOrderToPreviouslyRedeemedLegacyReservation() {
        CouponRedemption redemption = redemption(501L, Instant.now().plusSeconds(1200));
        redemption.attachOrder(null);
        when(redemptions.findByPaymentId(501L)).thenReturn(Optional.of(redemption));

        service.attachOrder(501L, 801L);

        assertEquals(CouponRedemptionStatus.REDEEMED, redemption.getStatus());
        assertEquals(801L, redemption.getOrderId());
    }

    @Test
    void orderAttachmentParticipatesInTheOrderFinalizationTransaction() throws Exception {
        Transactional transaction = CouponService.class.getMethod("attachOrder", Long.class, Long.class)
                .getAnnotation(Transactional.class);

        assertNotNull(transaction);
        assertFalse(transaction.readOnly());
    }

    private CouponRedemption redemption(Long paymentId, Instant expiresAt) {
        return new CouponRedemption(coupon(null), 7L, paymentId, new BigDecimal("100.00"), expiresAt);
    }

    private Coupon coupon(Integer usageLimit) {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        return new Coupon("SAVE", "Test coupon", DiscountType.FIXED, new BigDecimal("100.00"),
                new BigDecimal("500.00"), null, today.minusDays(1), today.plusDays(1), usageLimit, 1, true);
    }
}
