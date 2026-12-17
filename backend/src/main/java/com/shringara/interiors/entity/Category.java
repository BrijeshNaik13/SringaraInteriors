package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "categories", uniqueConstraints = @UniqueConstraint(
        name = "uq_categories_parent_name",
        columnNames = {"category_name", "parent_category_id"}
))
public class Category {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "category_id") private Long id;
    @Column(name = "category_name", nullable = false, length = 100) private String name;
    @Column(columnDefinition = "text") private String description;
    @Column(name = "image_url", nullable = false, length = 2048) private String imageUrl;
    @Column(name = "is_active", nullable = false) private boolean active = true;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "parent_category_id") private Category parentCategory;
    @OneToMany(mappedBy = "parentCategory", fetch = FetchType.LAZY) private List<Category> subcategories = new ArrayList<>();
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected Category() {}
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getImageUrl() { return imageUrl; }
    public boolean isActive() { return active; }
    public Category getParentCategory() { return parentCategory; }
    public List<Category> getSubcategories() { return subcategories; }
    public void update(String name, String description, String imageUrl) { this.name=name; this.description=description; this.imageUrl=imageUrl; }
    public void setActive(boolean active) { this.active=active; }
    public void setParentCategory(Category parentCategory) { this.parentCategory=parentCategory; }
    public Category(String name, String description, String imageUrl) { this.name=name; this.description=description; this.imageUrl=imageUrl; }
}
