package com.shringara.interiors.repository;

import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.ProductStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    boolean existsBySkuIgnoreCase(String sku);
    boolean existsBySkuIgnoreCaseAndIdNot(String sku, Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findByIdForUpdate(@Param("id") Long id);
    Page<Product> findAllByNameContainingIgnoreCaseOrSkuContainingIgnoreCase(String name, String sku, Pageable pageable);
    Page<Product> findAllBy(Pageable pageable);
    @EntityGraph(attributePaths = {"category", "images"})
    @Query("""
        select p from Product p
        where (:query is null or lower(p.name) like lower(concat('%',:query,'%'))
               or lower(p.sku) like lower(concat('%',:query,'%'))
               or (:productId is not null and p.id=:productId))
          and (:categoryId is null or p.category.id=:categoryId)
          and (:status is null or p.status=:status)
          and (:featured is null or p.isFeatured=:featured)
          and (:newOnly is null or p.isNew=:newOnly)
          and (:stockFilter='all' or (:stockFilter='in' and p.stock>0)
               or (:stockFilter='low' and p.stock>0 and p.stock<=5)
               or (:stockFilter='out' and p.stock=0))
        """)
    Page<Product> adminSearch(@Param("query") String query,@Param("productId") Long productId,@Param("categoryId") Long categoryId,@Param("status") ProductStatus status,@Param("featured") Boolean featured,@Param("newOnly") Boolean newOnly,@Param("stockFilter") String stockFilter,Pageable pageable);
    @EntityGraph(attributePaths = {"category", "images"})
    @Query("""
        select distinct p from Product p
        where (:query is null or lower(p.name) like lower(concat('%',:query,'%'))
               or lower(p.sku) like lower(concat('%',:query,'%')))
          and (:categoryId is null or p.category.id=:categoryId)
          and (:stockFilter='all' or (:stockFilter='in' and p.stock>5)
               or (:stockFilter='low' and p.stock>0 and p.stock<=5)
               or (:stockFilter='out' and p.stock=0))
        """)
    Page<Product> inventorySearch(@Param("query") String query,@Param("categoryId") Long categoryId,@Param("stockFilter") String stockFilter,Pageable pageable);
    long countByStockLessThanEqual(int threshold);
    long countByStock(int stock);
    long countByStockLessThan(int stock);
    @EntityGraph(attributePaths = {"category", "images"})
    @Query("""
        select distinct p from Product p
        where p.status = :status
          and (:categoryId is null or p.category.id = :categoryId)
          and (:query is null or lower(p.name) like lower(concat('%', :query, '%'))
               or lower(coalesce(p.description, '')) like lower(concat('%', :query, '%'))
               or lower(p.category.name) like lower(concat('%', :query, '%')))
          and (:minPrice is null or p.price >= :minPrice)
          and (:maxPrice is null or p.price <= :maxPrice)
          and (:inStock is null or (:inStock = true and p.stock > 0) or (:inStock = false and p.stock = 0))
          and (:featured is null or p.isFeatured = :featured)
          and (:newOnly is null or p.isNew = :newOnly)
          and p.category.active = true
        """)
    List<Product> search(@Param("status") ProductStatus status, @Param("categoryId") Long categoryId,
                         @Param("query") String query, @Param("minPrice") BigDecimal minPrice,
                         @Param("maxPrice") BigDecimal maxPrice, @Param("inStock") Boolean inStock,
                         @Param("featured") Boolean featured, @Param("newOnly") Boolean newOnly);
    @EntityGraph(attributePaths = {"category", "images"})
    @Query("""
        select distinct p from Product p
        where p.status = :status
          and p.category.id in :categoryIds
          and (:query is null or lower(p.name) like lower(concat('%', :query, '%'))
               or lower(coalesce(p.description, '')) like lower(concat('%', :query, '%'))
               or lower(p.category.name) like lower(concat('%', :query, '%')))
          and (:minPrice is null or p.price >= :minPrice)
          and (:maxPrice is null or p.price <= :maxPrice)
          and (:inStock is null or (:inStock = true and p.stock > 0) or (:inStock = false and p.stock = 0))
          and (:featured is null or p.isFeatured = :featured)
          and (:newOnly is null or p.isNew = :newOnly)
          and p.category.active = true
        """)
    List<Product> searchByCategoryIds(@Param("categoryIds") Collection<Long> categoryIds,
                         @Param("status") ProductStatus status, @Param("query") String query,
                         @Param("minPrice") BigDecimal minPrice, @Param("maxPrice") BigDecimal maxPrice,
                         @Param("inStock") Boolean inStock, @Param("featured") Boolean featured,
                         @Param("newOnly") Boolean newOnly);
    @EntityGraph(attributePaths = {"category", "images"})
    Optional<Product> findByIdAndStatus(Long id, ProductStatus status);
    Optional<Product> findByIdAndStatusAndCategoryActiveTrue(Long id, ProductStatus status);
    long countByCategoryIdAndStatus(Long categoryId, ProductStatus status);
    long countByCategoryId(Long categoryId);
    @Query(value = "select exists(select 1 from cart_items where product_id = :id)", nativeQuery = true)
    boolean isReferencedByCart(@Param("id") Long id);
}
