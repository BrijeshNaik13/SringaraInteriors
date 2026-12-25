package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments", uniqueConstraints = {
        @UniqueConstraint(name = "uq_payments_razorpay_order_id", columnNames = "razorpay_order_id"),
        @UniqueConstraint(name = "uq_payments_razorpay_payment_id", columnNames = "razorpay_payment_id"),
        @UniqueConstraint(name = "uq_payments_idempotency_key", columnNames = "idempotency_key")
})
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payment_id") private Long id;
    @Column(name = "order_id") private Long orderId;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "payment_method", nullable = false, length = 32) private String paymentMethod = "OTHER";
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "payment_status", nullable = false, length = 24) private PaymentStatus status = PaymentStatus.CREATED;
    @Column(name = "provider_reference", length = 128) private String providerReference;
    @Column(name = "idempotency_key", length = 64) private String idempotencyKey;
    @Column(name = "razorpay_order_id", length = 64) private String razorpayOrderId;
    @Column(name = "razorpay_payment_id", length = 64) private String razorpayPaymentId;
    @Column(name = "purchase_snapshot", columnDefinition = "longtext") private String purchaseSnapshot;
    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2) private BigDecimal discountAmount = BigDecimal.ZERO;
    @Column(name = "coupon_code", length = 40) private String couponCode;
    @Column(nullable = false, length = 3) private String currency = "INR";
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal amount;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected Payment() {}
    public Payment(Long userId, BigDecimal amount, String currency, String razorpayOrderId, String purchaseSnapshot) {
        this(userId,amount,currency,razorpayOrderId,purchaseSnapshot,BigDecimal.ZERO,null);
    }
    public Payment(Long userId, BigDecimal amount, String currency, String razorpayOrderId, String purchaseSnapshot, BigDecimal discountAmount, String couponCode) {
        this.userId = userId;
        this.amount = amount;
        this.currency = currency;
        this.razorpayOrderId = razorpayOrderId;
        this.purchaseSnapshot = purchaseSnapshot;
        this.discountAmount = discountAmount;
        this.couponCode = couponCode;
    }
    public Payment(Long userId, BigDecimal amount, String currency, String purchaseSnapshot,
                   BigDecimal discountAmount, String couponCode, String idempotencyKey, String providerReference) {
        this(userId, amount, currency, null, purchaseSnapshot, discountAmount, couponCode);
        this.idempotencyKey = idempotencyKey;
        this.providerReference = providerReference;
    }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getOrderId() { return orderId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getRazorpayOrderId() { return razorpayOrderId; }
    public String getRazorpayPaymentId() { return razorpayPaymentId; }
    public String getPurchaseSnapshot() { return purchaseSnapshot; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public String getCouponCode() { return couponCode; }
    public String getProviderReference() { return providerReference; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public PaymentStatus getStatus() { return status; }
    public String getPaymentMethod() { return paymentMethod; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public boolean hasRefundStatus() {
        return this.status == PaymentStatus.REFUNDED || this.status == PaymentStatus.PARTIALLY_REFUNDED;
    }
    public void markSuccess(String paymentId) {
        if (hasRefundStatus()) throw new IllegalStateException("A refunded payment cannot be marked successful.");
        this.razorpayPaymentId = paymentId;
        this.status = PaymentStatus.SUCCESS;
    }
    public void attachRazorpayOrder(String orderId) {
        if (this.razorpayOrderId != null && !this.razorpayOrderId.equals(orderId)) {
            throw new IllegalStateException("Payment attempt is already associated with another provider order.");
        }
        this.razorpayOrderId = orderId;
    }
    public void markPending() {
        if (this.status != PaymentStatus.SUCCESS && !hasRefundStatus()) this.status = PaymentStatus.PENDING;
    }
    public void markAuthorized(String paymentId) {
        if (this.status != PaymentStatus.SUCCESS && !hasRefundStatus()) {
            this.razorpayPaymentId = paymentId;
            this.status = PaymentStatus.AUTHORIZED;
        }
    }
    public void markRefundStatus(String paymentId, PaymentStatus refundStatus) {
        if (refundStatus != PaymentStatus.REFUNDED && refundStatus != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new IllegalArgumentException("A refund status is required.");
        }
        if (this.status == PaymentStatus.REFUNDED && refundStatus == PaymentStatus.PARTIALLY_REFUNDED) return;
        this.razorpayPaymentId = paymentId;
        this.status = refundStatus;
    }
    public void setProviderPaymentIdForUncaptured(String paymentId) {
        if (this.status != PaymentStatus.SUCCESS && !hasRefundStatus() && paymentId != null && !paymentId.isBlank()) {
            this.razorpayPaymentId = paymentId;
        }
    }
    public void markFailed() {
        if (this.status != PaymentStatus.SUCCESS && !hasRefundStatus()) this.status = PaymentStatus.FAILED;
    }
    public void markCancelled() {
        if (this.status != PaymentStatus.SUCCESS && !hasRefundStatus()) this.status = PaymentStatus.CANCELLED;
    }
    public void linkOrder(Long orderId) {
        if (this.orderId != null && !this.orderId.equals(orderId)) throw new IllegalStateException("Payment is already linked to another order.");
        this.orderId = orderId;
    }
}
