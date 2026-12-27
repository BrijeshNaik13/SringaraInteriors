package com.shringara.interiors.repository;
import com.shringara.interiors.entity.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
public interface CouponRepository extends JpaRepository<Coupon,Long> {
    Optional<Coupon> findByCodeIgnoreCase(String code);
    @Query(value = "SELECT * FROM coupons WHERE UPPER(coupon_code) = UPPER(:code) FOR UPDATE", nativeQuery = true)
    Optional<Coupon> findByCodeForUpdate(@Param("code") String code);
}
