package com.shringara.interiors.service;

import com.shringara.interiors.dto.CategoryResponse;
import com.shringara.interiors.entity.Category;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.repository.CategoryRepository;
import com.shringara.interiors.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CategoryService {
    private final CategoryRepository categories;
    private final ProductRepository products;

    public CategoryService(CategoryRepository categories, ProductRepository products) {
        this.categories = categories;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list() {
        List<Category> activeCategories = categories.findAllByActiveTrueOrderByNameAsc();
        Map<Long, CategoryNode> nodes = new LinkedHashMap<>();
        activeCategories.forEach(category -> nodes.put(category.getId(), new CategoryNode(category,
                products.countByCategoryIdAndStatus(category.getId(), ProductStatus.ACTIVE))));

        List<CategoryNode> roots = new ArrayList<>();
        nodes.values().forEach(node -> {
            Category parent = node.category.getParentCategory();
            CategoryNode parentNode = parent == null ? null : nodes.get(parent.getId());
            if (parentNode == null) roots.add(node);
            else parentNode.children.add(node);
        });
        return roots.stream().map(this::toResponse).toList();
    }

    private CategoryResponse toResponse(CategoryNode node) {
        List<CategoryResponse> children = node.children.stream().map(this::toResponse).toList();
        long subtreeCount = node.directProductCount + children.stream().mapToLong(CategoryResponse::productCount).sum();
        Category parent = node.category.getParentCategory();
        Long parentId = parent == null || !parent.isActive() ? null : parent.getId();
        return new CategoryResponse(node.category.getId(), node.category.getName(), node.category.getDescription(),
                node.category.getImageUrl(), subtreeCount, parentId, children);
    }

    private static final class CategoryNode {
        private final Category category;
        private final long directProductCount;
        private final List<CategoryNode> children = new ArrayList<>();

        private CategoryNode(Category category, long directProductCount) {
            this.category = category;
            this.directProductCount = directProductCount;
        }
    }
}
