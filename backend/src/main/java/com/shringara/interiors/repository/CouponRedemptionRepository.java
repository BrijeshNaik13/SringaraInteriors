package com.shringara.interiors.repository;
import com.shringara.interiors.entity.CouponRedemption;
import com.shringara.interiors.entity.CouponRedemptionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption,Long> {
    long countByCouponIdAndStatus(Long couponId, CouponRedemptionStatus status);
    long countByCouponIdAndStatusAndExpiresAtAfter(Long couponId, CouponRedemptionStatus status, Instant now);
    long countByCouponIdAndUserIdAndStatus(Long couponId, Long userId, CouponRedemptionStatus status);
    long countByCouponIdAndUserIdAndStatusAndExpiresAtAfter(Long couponId, Long userId, CouponRedemptionStatus status, Instant now);
    Optional<CouponRedemption> findByPaymentId(Long paymentId);
    List<CouponRedemption> findAllByCouponIdOrderByCreatedAtDesc(Long couponId);
}
