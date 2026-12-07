package com.shringara.interiors.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "order_items", indexes = {
        @Index(name = "idx_order_items_order", columnList = "order_id"),
        @Index(name = "idx_order_items_product", columnList = "product_id")
})
public class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "order_item_id") private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "order_id", nullable = false)
    private Order order;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "product_id", nullable = false)
    private Product product;
    @Column(name = "product_name_snapshot", nullable = false, length = 200) private String productName;
    @Column(name = "sku_snapshot", nullable = false, length = 64) private String sku;
    @Column(nullable = false) private int quantity;
    @Column(name = "price_per_unit", nullable = false, precision = 12, scale = 2) private BigDecimal pricePerUnit;
    @Column(name = "total_price", precision = 22, scale = 2, insertable = false, updatable = false)
    private BigDecimal totalPrice;

    protected OrderItem() {}
    public OrderItem(Product product, String productName, String sku, int quantity, BigDecimal pricePerUnit) {
        this.product = product;
        this.productName = productName;
        this.sku = sku;
        this.quantity = quantity;
        this.pricePerUnit = pricePerUnit;
    }
    void setOrder(Order order) { this.order = order; }
    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public String getProductName() { return productName; }
    public String getSku() { return sku; }
    public int getQuantity() { return quantity; }
    public BigDecimal getPricePerUnit() { return pricePerUnit; }
    public BigDecimal getTotalPrice() { return totalPrice != null ? totalPrice : pricePerUnit.multiply(BigDecimal.valueOf(quantity)); }
}
