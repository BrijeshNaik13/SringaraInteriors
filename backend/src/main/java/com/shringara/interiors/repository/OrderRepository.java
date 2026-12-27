package com.shringara.interiors.repository;

import com.shringara.interiors.entity.Order;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.shringara.interiors.entity.OrderStatus;
import java.time.Instant;
import java.util.Collection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {
    long countByCreatedAtAfter(Instant since);
    long countByStatus(OrderStatus status);
    long countByStatusIn(Collection<OrderStatus> statuses);
    long countByUserId(Long userId);
    Page<Order> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<Order> findAllByStatusOrderByCreatedAtDesc(OrderStatus status, Pageable pageable);
    @Query(value = "SELECT * FROM orders WHERE order_id = :id FOR UPDATE", nativeQuery = true)
    Optional<Order> findByIdForUpdate(@Param("id") Long id);
    @EntityGraph(attributePaths = {"items", "items.product", "items.product.category"})
    Page<Order> findAllByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
    @EntityGraph(attributePaths = {"items", "items.product", "items.product.category"})
    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"items", "items.product", "items.product.category"})
    Optional<Order> findByIdAndUserId(Long id, Long userId);
    @EntityGraph(attributePaths = {"items"})
    @Query(value = "SELECT * FROM orders WHERE order_id = :id AND user_id = :userId FOR UPDATE", nativeQuery = true)
    Optional<Order> findByIdAndUserIdForUpdate(@Param("id") Long id,@Param("userId") Long userId);
}
