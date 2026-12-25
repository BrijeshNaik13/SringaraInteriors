package com.shringara.interiors.repository;

import com.shringara.interiors.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.List;
import java.math.BigDecimal;
import java.time.Instant;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    long countByStatus(com.shringara.interiors.entity.PaymentStatus status);
    @Query(value = "select coalesce(sum(o.total_amount), 0) from orders o where o.order_status <> 'CANCELLED' and exists (select 1 from payments p where p.order_id=o.order_id and p.payment_status='SUCCESS')", nativeQuery = true)
    BigDecimal successfulAmount();
    @Query(value = "select coalesce(sum(o.total_amount), 0) from orders o where o.order_status <> 'CANCELLED' and exists (select 1 from payments p where p.order_id=o.order_id and p.payment_status='SUCCESS' and p.updated_at >= :start)", nativeQuery = true)
    BigDecimal successfulAmountSince(@Param("start") Instant start);
    @Query(value = "select count(distinct o.order_id) from payments p join orders o on p.order_id = o.order_id where p.payment_status = 'SUCCESS' and o.order_status <> 'CANCELLED'", nativeQuery = true)
    long successfulOrderCount();
    Optional<Payment> findByRazorpayOrderId(String razorpayOrderId);
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    @Query("select p from Payment p where p.userId = :userId and p.orderId is null and p.status in :statuses order by p.createdAt desc")
    List<Payment> findRecoverableAttempts(@Param("userId") Long userId,
                                          @Param("statuses") java.util.Collection<com.shringara.interiors.entity.PaymentStatus> statuses,
                                          org.springframework.data.domain.Pageable pageable);
    Optional<Payment> findByIdAndUserId(Long id, Long userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.razorpayOrderId = :orderId")
    Optional<Payment> findByRazorpayOrderIdForUpdate(@Param("orderId") String orderId);
    Optional<Payment> findByOrderId(Long orderId);
    boolean existsByRazorpayPaymentId(String razorpayPaymentId);
}
