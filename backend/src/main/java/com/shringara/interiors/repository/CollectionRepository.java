package com.shringara.interiors.repository;

import com.shringara.interiors.entity.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CollectionRepository extends JpaRepository<Collection, Long> {
    List<Collection> findAllByOrderByDisplayOrderAsc();
    List<Collection> findAllByActiveOrderByDisplayOrderAsc(boolean active);
    List<Collection> findByNameContainingIgnoreCaseOrderByDisplayOrderAsc(String name);
}
