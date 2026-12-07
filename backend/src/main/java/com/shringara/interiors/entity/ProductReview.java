package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;

@Entity
@Table(name = "product_reviews", uniqueConstraints = @UniqueConstraint(name = "uq_product_review_user_product", columnNames = {"user_id", "product_id"}), indexes = {
        @Index(name = "idx_product_reviews_product_status", columnList = "product_id,status"),
        @Index(name = "idx_product_reviews_user", columnList = "user_id")
})
public class ProductReview {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "review_id") private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false) private User user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "product_id", nullable = false) private Product product;
    @Column(nullable = false) private int rating;
    @Column(name = "review_text", nullable = false, columnDefinition = "text") private String text;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private ReviewStatus status = ReviewStatus.PENDING;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected ProductReview() {}
    public ProductReview(User user, Product product, int rating, String text) { this.user=user; this.product=product; this.rating=rating; this.text=text; this.status=ReviewStatus.PENDING; }
    public Long getId() { return id; }
    public User getUser() { return user; }
    public Product getProduct() { return product; }
    public int getRating() { return rating; }
    public String getText() { return text; }
    public ReviewStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public void update(int rating, String text) { this.rating=rating; this.text=text; this.status=ReviewStatus.PENDING; }
    public void setStatus(ReviewStatus status) { this.status=status; }
}
