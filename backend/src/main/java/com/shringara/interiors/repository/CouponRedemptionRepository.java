package com.shringara.interiors.repository;
import com.shringara.interiors.entity.CouponRedemption;
import com.shringara.interiors.entity.CouponRedemptionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption,Long> {
    long countByCouponIdAndStatus(Long couponId, CouponRedemptionStatus status);
    long countByCouponIdAndUserIdAndStatus(Long couponId, Long userId, CouponRedemptionStatus status);
    @Query(value = "SELECT COUNT(*) FROM coupon_redemptions cr LEFT JOIN payments p ON p.payment_id = cr.payment_id " +
            "WHERE cr.coupon_id = :couponId AND cr.status = 'RESERVED' " +
            "AND (cr.expires_at > :now OR p.payment_status = 'SUCCESS')", nativeQuery = true)
    long countActiveReservationsByCouponId(@Param("couponId") Long couponId, @Param("now") Instant now);
    @Query(value = "SELECT COUNT(*) FROM coupon_redemptions cr LEFT JOIN payments p ON p.payment_id = cr.payment_id " +
            "WHERE cr.coupon_id = :couponId AND cr.user_id = :userId AND cr.status = 'RESERVED' " +
            "AND (cr.expires_at > :now OR p.payment_status = 'SUCCESS')", nativeQuery = true)
    long countActiveReservationsByCouponIdAndUserId(@Param("couponId") Long couponId,
                                                     @Param("userId") Long userId,
                                                     @Param("now") Instant now);
    @Query(value = "SELECT COUNT(*) FROM payments WHERE payment_id = :paymentId AND payment_status = 'SUCCESS'",
            nativeQuery = true)
    long countSuccessfulPaymentsById(@Param("paymentId") Long paymentId);
    Optional<CouponRedemption> findByPaymentId(Long paymentId);
    List<CouponRedemption> findAllByCouponIdOrderByCreatedAtDesc(Long couponId);
}
