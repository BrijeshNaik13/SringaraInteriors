package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notifications_user_unread", columnList = "user_id,is_read,created_at"),
        @Index(name = "idx_notifications_audience", columnList = "audience,created_at")
})
public class StoreNotification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "notification_id") private Long id;
    @Column(name = "user_id") private Long userId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private NotificationAudience audience;
    @Column(nullable = false, length = 40) private String type;
    @Column(nullable = false, length = 160) private String title;
    @Column(nullable = false, length = 500) private String message;
    @Column(name = "order_id") private Long orderId;
    @Column(name = "is_read", nullable = false) private boolean read;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    protected StoreNotification() {}
    public StoreNotification(Long userId, NotificationAudience audience, String type, String title, String message, Long orderId) {
        this.userId=userId; this.audience=audience; this.type=type; this.title=title; this.message=message; this.orderId=orderId;
    }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public NotificationAudience getAudience() { return audience; }
    public String getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public Long getOrderId() { return orderId; }
    public boolean isRead() { return read; }
    public Instant getCreatedAt() { return createdAt; }
    public void markRead() { read=true; }
}
