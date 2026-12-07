package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders", indexes = {
        @Index(name = "idx_orders_user", columnList = "user_id"),
        @Index(name = "idx_orders_status", columnList = "order_status"),
        @Index(name = "idx_orders_user_date", columnList = "user_id,order_date")
})
public class Order {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "order_id") private Long id;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2) private BigDecimal totalAmount;
    @Column(nullable = false, length = 3) private String currency = "INR";
    @Column(name = "delivery_amount", nullable = false, precision = 12, scale = 2) private BigDecimal deliveryAmount;
    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2) private BigDecimal discountAmount = BigDecimal.ZERO;
    @Column(name = "coupon_code", length = 40) private String couponCode;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "order_status", nullable = false, length = 20) private OrderStatus status = OrderStatus.PLACED;
    @Column(name = "shipping_recipient_name", nullable = false, length = 150) private String recipientName;
    @Column(name = "shipping_phone", nullable = false, length = 32) private String phone;
    @Column(name = "shipping_address_line1", nullable = false, length = 255) private String addressLine1;
    @Column(name = "shipping_address_line2", length = 255) private String addressLine2;
    @Column(name = "shipping_city", nullable = false, length = 100) private String city;
    @Column(name = "shipping_region", length = 100) private String region;
    @Column(name = "shipping_postal_code", nullable = false, length = 32) private String postalCode;
    @Column(name = "shipping_country_code", nullable = false, length = 2) private String countryCode;
    @Column(name = "delivery_status", nullable = false, length = 32) private String deliveryStatus = "PROCESSING";
    @Column(name = "tracking_number", length = 100) private String trackingNumber;
    @Column(name = "courier_name", length = 120) private String courierName;
    @Column(name = "estimated_delivery_at") private Instant estimatedDeliveryAt;
    @Column(name = "order_date", nullable = false, insertable = false, updatable = false) private Instant orderDate;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC") private List<OrderItem> items = new ArrayList<>();

    protected Order() {}
    public Order(Long userId, BigDecimal totalAmount, String currency, BigDecimal deliveryAmount,
                 String recipientName, String phone, String addressLine1, String addressLine2,
                 String city, String region, String postalCode, String countryCode) {
        this(userId,totalAmount,currency,deliveryAmount,BigDecimal.ZERO,null,recipientName,phone,addressLine1,addressLine2,city,region,postalCode,countryCode);
    }
    public Order(Long userId, BigDecimal totalAmount, String currency, BigDecimal deliveryAmount, BigDecimal discountAmount, String couponCode,
                 String recipientName, String phone, String addressLine1, String addressLine2,
                 String city, String region, String postalCode, String countryCode) {
        this.userId = userId;
        this.totalAmount = totalAmount;
        this.currency = currency;
        this.deliveryAmount = deliveryAmount;
        this.discountAmount = discountAmount;
        this.couponCode = couponCode;
        this.recipientName = recipientName;
        this.phone = phone;
        this.addressLine1 = addressLine1;
        this.addressLine2 = addressLine2;
        this.city = city;
        this.region = region;
        this.postalCode = postalCode;
        this.countryCode = countryCode;
        this.status = OrderStatus.PLACED;
    }
    public void addItem(OrderItem item) { items.add(item); item.setOrder(this); }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getCurrency() { return currency; }
    public BigDecimal getDeliveryAmount() { return deliveryAmount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public String getCouponCode() { return couponCode; }
    public OrderStatus getStatus() { return status; }
    public void changeStatus(OrderStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt != null ? createdAt : orderDate; }
    public List<OrderItem> getItems() { return items; }
    public String getRecipientName() { return recipientName; }
    public String getPhone() { return phone; }
    public String getAddressLine1() { return addressLine1; }
    public String getAddressLine2() { return addressLine2; }
    public String getCity() { return city; }
    public String getRegion() { return region; }
    public String getPostalCode() { return postalCode; }
    public String getCountryCode() { return countryCode; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public String getTrackingNumber() { return trackingNumber; }
    public String getCourierName() { return courierName; }
    public Instant getEstimatedDeliveryAt() { return estimatedDeliveryAt; }
    public void updateDelivery(String status, String trackingNumber, String courierName, Instant estimatedDeliveryAt) {
        this.deliveryStatus=status; this.trackingNumber=trackingNumber; this.courierName=courierName; this.estimatedDeliveryAt=estimatedDeliveryAt;
    }
}
