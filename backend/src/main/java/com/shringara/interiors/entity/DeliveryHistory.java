package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

@Entity @Table(name="delivery_history", indexes=@Index(name="idx_delivery_history_order", columnList="order_id,created_at"))
public class DeliveryHistory {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="delivery_history_id") private Long id;
    @Column(name="order_id", nullable=false) private Long orderId;
    @Column(name="delivery_status", nullable=false, length=32) private String status;
    @Column(name="tracking_number", length=100) private String trackingNumber;
    @Column(name="courier_name", length=120) private String courierName;
    @CreationTimestamp @Column(name="created_at", nullable=false, updatable=false) private Instant createdAt;
    protected DeliveryHistory() {}
    public DeliveryHistory(Long orderId,String status,String trackingNumber,String courierName){this.orderId=orderId;this.status=status;this.trackingNumber=trackingNumber;this.courierName=courierName;}
    public Long getId(){return id;} public Long getOrderId(){return orderId;} public String getStatus(){return status;} public String getTrackingNumber(){return trackingNumber;} public String getCourierName(){return courierName;} public Instant getCreatedAt(){return createdAt;}
}
