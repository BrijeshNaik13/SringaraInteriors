package com.shringara.interiors.service;

import com.shringara.interiors.entity.Category;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.repository.CategoryRepository;
import com.shringara.interiors.repository.ProductRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CategoryServiceTest {
    @Test
    void returnsRootAndChildCategoriesWithIdsAndAggregateCounts() {
        Category parent = mockCategory(10L, "Furniture", null, true);
        Category child = mockCategory(11L, "Chairs", parent, true);
        CategoryRepository categories = mock(CategoryRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        when(categories.findAllByActiveTrueOrderByNameAsc()).thenReturn(List.of(child, parent));
        when(products.countByCategoryIdAndStatus(10L, ProductStatus.ACTIVE)).thenReturn(2L);
        when(products.countByCategoryIdAndStatus(11L, ProductStatus.ACTIVE)).thenReturn(3L);

        var result = new CategoryService(categories, products).list();

        assertEquals(1, result.size());
        assertEquals(10L, result.getFirst().id());
        assertNull(result.getFirst().parentCategoryId());
        assertEquals(5L, result.getFirst().productCount());
        assertEquals(1, result.getFirst().subcategories().size());
        assertEquals(11L, result.getFirst().subcategories().getFirst().id());
        assertEquals(10L, result.getFirst().subcategories().getFirst().parentCategoryId());
        assertEquals(3L, result.getFirst().subcategories().getFirst().productCount());
    }

    @Test
    void returnsEachCategoryOnlyOnceAndKeepsParentlessCategoriesAsRoots() {
        Category root = mockCategory(20L, "Lighting", null, true);
        CategoryRepository categories = mock(CategoryRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        when(categories.findAllByActiveTrueOrderByNameAsc()).thenReturn(List.of(root, root));
        when(products.countByCategoryIdAndStatus(20L, ProductStatus.ACTIVE)).thenReturn(0L);

        var result = new CategoryService(categories, products).list();

        assertEquals(1, result.size());
        assertEquals(20L, result.getFirst().id());
        assertTrue(result.getFirst().subcategories().isEmpty());
    }

    private static Category mockCategory(Long id, String name, Category parent, boolean active) {
        Category category = mock(Category.class);
        when(category.getId()).thenReturn(id);
        when(category.getName()).thenReturn(name);
        when(category.getDescription()).thenReturn(null);
        when(category.getImageUrl()).thenReturn("/" + name + ".jpg");
        when(category.getParentCategory()).thenReturn(parent);
        when(category.isActive()).thenReturn(active);
        return category;
    }
}
