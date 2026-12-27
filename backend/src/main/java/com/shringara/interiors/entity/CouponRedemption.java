package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "coupon_redemptions", indexes = {
        @Index(name = "idx_coupon_redemptions_coupon_state", columnList = "coupon_id,status"),
        @Index(name = "idx_coupon_redemptions_user_state", columnList = "user_id,status")
})
public class CouponRedemption {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "redemption_id") private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "coupon_id", nullable = false) private Coupon coupon;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "payment_id", nullable = false, unique = true) private Long paymentId;
    @Column(name = "order_id") private Long orderId;
    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2) private BigDecimal discountAmount;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private CouponRedemptionStatus status = CouponRedemptionStatus.RESERVED;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    protected CouponRedemption() {}
    public CouponRedemption(Coupon coupon, Long userId, Long paymentId, BigDecimal discountAmount, Instant expiresAt) {
        this.coupon = coupon; this.userId = userId; this.paymentId = paymentId; this.discountAmount = discountAmount; this.expiresAt = expiresAt;
    }
    public Long getId() { return id; }
    public Coupon getCoupon() { return coupon; }
    public Long getUserId() { return userId; }
    public Long getPaymentId() { return paymentId; }
    public Long getOrderId() { return orderId; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public CouponRedemptionStatus getStatus() { return status; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void attachOrder(Long orderId) {
        if (this.status == CouponRedemptionStatus.RESERVED) {
            this.status = CouponRedemptionStatus.REDEEMED;
            this.orderId = orderId;
        } else if (this.status == CouponRedemptionStatus.REDEEMED && this.orderId == null) {
            // Recover legacy captured payments that were redeemed before their order existed.
            this.orderId = orderId;
        }
    }
    public void release() { if (this.status == CouponRedemptionStatus.RESERVED) this.status = CouponRedemptionStatus.RELEASED; }
}
