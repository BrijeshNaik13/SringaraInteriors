package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "collections")
public class Collection {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "collection_id") private Long id;
    @Column(name = "collection_name", nullable = false, unique = true, length = 120) private String name;
    @Column(nullable = false, columnDefinition = "text") private String description;
    @Column(name = "image_url", nullable = false, length = 2048) private String imageUrl;
    @Column(name = "display_order", nullable = false, unique = true) private int displayOrder;
    @Column(name = "is_active", nullable = false) private boolean active = true;
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "collection_products", joinColumns = @JoinColumn(name = "collection_id"), inverseJoinColumns = @JoinColumn(name = "product_id"))
    private Set<Product> products = new LinkedHashSet<>();
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected Collection() {}
    public Collection(String name, String description, String imageUrl, int displayOrder, boolean active) {
        update(name, description, imageUrl, displayOrder, active, Set.of());
    }
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getImageUrl() { return imageUrl; }
    public int getDisplayOrder() { return displayOrder; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isActive() { return active; }
    public Set<Product> getProducts() { return products; }
    public void update(String name, String description, String imageUrl, int displayOrder, boolean active, Set<Product> products) {
        this.name = name; this.description = description; this.imageUrl = imageUrl; this.displayOrder = displayOrder; this.active = active;
        Set<Product> copy = products == null ? Set.of() : new LinkedHashSet<>(products);
        this.products.clear(); this.products.addAll(copy);
    }
}
