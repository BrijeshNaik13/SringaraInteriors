package com.shringara.interiors.repository;
import com.shringara.interiors.entity.ProductReview;
import com.shringara.interiors.entity.ReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
public interface ProductReviewRepository extends JpaRepository<ProductReview,Long> {
    List<ProductReview> findAllByProductIdAndStatusOrderByCreatedAtDesc(Long productId, ReviewStatus status);
    List<ProductReview> findAllByOrderByCreatedAtDesc();
    List<ProductReview> findAllByStatusOrderByCreatedAtDesc(ReviewStatus status);
    Optional<ProductReview> findByIdAndUserId(Long id, Long userId);
    boolean existsByUserIdAndProductId(Long userId, Long productId);
    @Query("select avg(r.rating) from ProductReview r where r.product.id=:productId and r.status=:status")
    BigDecimal averageRating(@Param("productId") Long productId,@Param("status") ReviewStatus status);
    @Query(value = "select exists(select 1 from order_items oi join orders o on o.order_id=oi.order_id join payments p on p.order_id=o.order_id where o.user_id=:userId and oi.product_id=:productId and p.payment_status='SUCCESS' and o.order_status<>'CANCELLED')", nativeQuery = true)
    boolean hasPurchasedAndPaid(@Param("userId") Long userId,@Param("productId") Long productId);
}
