package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "products", indexes = @Index(name = "idx_products_category_status", columnList = "category_id,status"))
public class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "product_id") private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "category_id", nullable = false) private Category category;
    @Column(nullable = false, unique = true, length = 64) private String sku;
    @Column(name = "product_name", nullable = false, length = 200) private String name;
    @Column(columnDefinition = "text") private String description;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal price;
    @Column(nullable = false, precision = 2, scale = 1) private BigDecimal rating;
    @Column(nullable = false) private int stock;
    @Column(nullable = false, length = 255) private String material;
    @Column(nullable = false, length = 255) private String dimensions;
    @Column(name = "care_instructions", nullable = false, columnDefinition = "text") private String careInstructions;
    @Column(name = "is_new", nullable = false) private boolean isNew;
    @Column(name = "is_featured", nullable = false) private boolean isFeatured;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR) @Column(nullable = false, length = 16) private ProductStatus status = ProductStatus.ACTIVE;
    @OneToMany(mappedBy = "product", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true) private List<ProductImage> images = new ArrayList<>();
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected Product() {}
    public Product(Category category, String sku, String name, String description, BigDecimal price, BigDecimal rating, int stock, String material, String dimensions, String careInstructions, boolean isNew, boolean isFeatured) { this.category = category; this.sku = sku; this.name = name; this.description = description; this.price = price; this.rating = rating; this.stock = stock; this.material = material; this.dimensions = dimensions; this.careInstructions = careInstructions; this.isNew = isNew; this.isFeatured = isFeatured; }
    public void update(Category category, String sku, String name, String description, BigDecimal price, BigDecimal rating, int stock, String material, String dimensions, String careInstructions, boolean isNew, boolean isFeatured, ProductStatus status) { this.category = category; this.sku = sku; this.name = name; this.description = description; this.price = price; this.rating = rating; this.stock = stock; this.material = material; this.dimensions = dimensions; this.careInstructions = careInstructions; this.isNew = isNew; this.isFeatured = isFeatured; this.status = status; }
    public void replaceImages(List<String> urls) {
        if (urls == null) return;
        Map<String, Boolean> requested = new LinkedHashMap<>();
        for (int i = 0; i < urls.size(); i++) requested.putIfAbsent(urls.get(i).trim(), i == 0);

        images.removeIf(image -> !requested.containsKey(image.getImageUrl()));
        Map<String, ProductImage> existing = new java.util.HashMap<>();
        for (ProductImage image : images) {
            image.changePrimary(requested.get(image.getImageUrl()));
            existing.putIfAbsent(image.getImageUrl(), image);
        }
        requested.forEach((url, primary) -> {
            if (!existing.containsKey(url)) images.add(new ProductImage(this, url, primary));
        });
    }
    public Long getId() { return id; }
    public Category getCategory() { return category; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BigDecimal getPrice() { return price; }
    public BigDecimal getRating() { return rating; }
    public int getStock() { return stock; }
    public String getMaterial() { return material; }
    public String getDimensions() { return dimensions; }
    public String getCareInstructions() { return careInstructions; }
    public boolean isNew() { return isNew; }
    public boolean isFeatured() { return isFeatured; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public ProductStatus getStatus() { return status; }
    public List<ProductImage> getImages() { return images; }
    public void changeStock(int stock) { this.stock = stock; }
    public void updateRating(BigDecimal rating) { this.rating = rating == null ? BigDecimal.ZERO.setScale(1) : rating.setScale(1, java.math.RoundingMode.HALF_UP); }
}
