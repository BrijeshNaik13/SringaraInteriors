package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "coupons")
public class Coupon {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "coupon_id") private Long id;
    @Column(name = "coupon_code", nullable = false, unique = true, length = 40) private String code;
    @Column(nullable = false, length = 255) private String description;
    @Enumerated(EnumType.STRING) @Column(name = "discount_type", nullable = false, length = 16) private DiscountType discountType;
    @Column(name = "discount_value", nullable = false, precision = 12, scale = 2) private BigDecimal discountValue;
    @Column(name = "minimum_order_amount", nullable = false, precision = 12, scale = 2) private BigDecimal minimumOrderAmount;
    @Column(name = "maximum_discount_amount", precision = 12, scale = 2) private BigDecimal maximumDiscountAmount;
    @Column(name = "starts_on", nullable = false) private LocalDate startsOn;
    @Column(name = "expires_on", nullable = false) private LocalDate expiresOn;
    @Column(name = "usage_limit") private Integer usageLimit;
    @Column(name = "per_customer_limit", nullable = false) private int perCustomerLimit;
    @Column(name = "is_active", nullable = false) private boolean active = true;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected Coupon() {}
    public Coupon(String code, String description, DiscountType discountType, BigDecimal discountValue, BigDecimal minimumOrderAmount,
                  BigDecimal maximumDiscountAmount, LocalDate startsOn, LocalDate expiresOn, Integer usageLimit, int perCustomerLimit, boolean active) {
        update(code, description, discountType, discountValue, minimumOrderAmount, maximumDiscountAmount, startsOn, expiresOn, usageLimit, perCustomerLimit, active);
    }
    public void update(String code, String description, DiscountType discountType, BigDecimal discountValue, BigDecimal minimumOrderAmount,
                       BigDecimal maximumDiscountAmount, LocalDate startsOn, LocalDate expiresOn, Integer usageLimit, int perCustomerLimit, boolean active) {
        this.code = code; this.description = description; this.discountType = discountType; this.discountValue = discountValue;
        this.minimumOrderAmount = minimumOrderAmount; this.maximumDiscountAmount = maximumDiscountAmount;
        this.startsOn = startsOn; this.expiresOn = expiresOn; this.usageLimit = usageLimit; this.perCustomerLimit = perCustomerLimit; this.active = active;
    }
    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getDescription() { return description; }
    public DiscountType getDiscountType() { return discountType; }
    public BigDecimal getDiscountValue() { return discountValue; }
    public BigDecimal getMinimumOrderAmount() { return minimumOrderAmount; }
    public BigDecimal getMaximumDiscountAmount() { return maximumDiscountAmount; }
    public LocalDate getStartsOn() { return startsOn; }
    public LocalDate getExpiresOn() { return expiresOn; }
    public Integer getUsageLimit() { return usageLimit; }
    public int getPerCustomerLimit() { return perCustomerLimit; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}
