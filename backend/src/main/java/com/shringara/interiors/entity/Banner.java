package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;

@Entity
@Table(name = "banners")
public class Banner {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "banner_id") private Long id;
    @Column(nullable = false, length = 160) private String title;
    @Column(length = 300) private String subtitle;
    @Column(name = "image_url", nullable = false, length = 2048) private String imageUrl;
    @Column(name = "button_text", nullable = false, length = 60) private String buttonText;
    @Column(name = "destination_url", nullable = false, length = 2048) private String destinationUrl;
    @Column(name = "display_order", nullable = false, unique = true) private int displayOrder;
    @Column(name = "starts_at") private Instant startsAt;
    @Column(name = "ends_at") private Instant endsAt;
    @Column(name = "is_active", nullable = false) private boolean active = true;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    public Banner() {}
    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getSubtitle() { return subtitle; }
    public String getImageUrl() { return imageUrl; }
    public String getButtonText() { return buttonText; }
    public String getDestinationUrl() { return destinationUrl; }
    public int getDisplayOrder() { return displayOrder; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public void update(String title, String subtitle, String imageUrl, String buttonText, String destinationUrl,
                       int displayOrder, Instant startsAt, Instant endsAt, boolean active) {
        this.title = title; this.subtitle = subtitle; this.imageUrl = imageUrl; this.buttonText = buttonText;
        this.destinationUrl = destinationUrl; this.displayOrder = displayOrder; this.startsAt = startsAt;
        this.endsAt = endsAt; this.active = active;
    }
}
