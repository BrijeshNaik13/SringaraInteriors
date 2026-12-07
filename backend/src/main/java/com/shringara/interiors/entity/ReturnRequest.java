package com.shringara.interiors.entity;
import jakarta.persistence.*; import org.hibernate.annotations.CreationTimestamp; import org.hibernate.annotations.UpdateTimestamp; import java.time.Instant;
@Entity @Table(name="return_requests",indexes={@Index(name="idx_returns_user_status",columnList="user_id,status"),@Index(name="idx_returns_order_item",columnList="order_item_id")})
public class ReturnRequest{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="return_id") private Long id;
 @Column(name="user_id",nullable=false) private Long userId; @Column(name="order_id",nullable=false) private Long orderId; @Column(name="order_item_id",nullable=false) private Long orderItemId; @Column(nullable=false) private int quantity;
 @Column(nullable=false,length=500) private String reason; @Column(name="supporting_info",length=2000) private String supportingInfo;
 @Column(nullable=false,length=24) private String status="REQUESTED"; @Column(name="rejection_reason",length=500) private String rejectionReason;
 @CreationTimestamp @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt; @UpdateTimestamp @Column(name="updated_at",nullable=false) private Instant updatedAt;
 protected ReturnRequest(){} public ReturnRequest(Long user,Long order,Long item,int qty,String reason,String info){userId=user;orderId=order;orderItemId=item;quantity=qty;this.reason=reason;supportingInfo=info;}
 public Long getId(){return id;}public Long getUserId(){return userId;}public Long getOrderId(){return orderId;}public Long getOrderItemId(){return orderItemId;}public int getQuantity(){return quantity;}public String getReason(){return reason;}public String getSupportingInfo(){return supportingInfo;}public String getStatus(){return status;}public String getRejectionReason(){return rejectionReason;}public Instant getCreatedAt(){return createdAt;}public Instant getUpdatedAt(){return updatedAt;}
 public void changeStatus(String s,String rejection){status=s;rejectionReason=rejection;}
}
