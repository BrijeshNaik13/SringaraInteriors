package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

@Entity
@Table(name = "product_images", indexes = @Index(name = "idx_product_images_product", columnList = "product_id"))
public class ProductImage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "product_image_id") private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "product_id", nullable = false) private Product product;
    @Column(name = "image_url", nullable = false, length = 2048) private String imageUrl;
    @Column(name = "is_primary", nullable = false) private boolean primary;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    protected ProductImage() {}
    public ProductImage(Product product, String imageUrl, boolean primary) { this.product = product; this.imageUrl = imageUrl; this.primary = primary; }
    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public String getImageUrl() { return imageUrl; }
    public boolean isPrimary() { return primary; }
    void changePrimary(boolean primary) { this.primary = primary; }
}
