package com.shringara.interiors.repository;

import com.shringara.interiors.entity.ProductImage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {
    List<ProductImage> findByProductIdInOrderByPrimaryDescIdAsc(Collection<Long> productIds);
}
