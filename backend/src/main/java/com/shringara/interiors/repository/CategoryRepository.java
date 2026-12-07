package com.shringara.interiors.repository;

import com.shringara.interiors.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    List<Category> findAllByOrderByNameAsc();
    List<Category> findAllByActiveTrueOrderByNameAsc();
    Page<Category> findAllByNameContainingIgnoreCase(String name, Pageable pageable);
    Page<Category> findAllBy(Pageable pageable);
    boolean existsByNameIgnoreCase(String name);
}
