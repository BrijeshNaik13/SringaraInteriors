package com.shringara.interiors.service;

import com.shringara.interiors.entity.Category;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.repository.CategoryRepository;
import com.shringara.interiors.repository.OrderItemRepository;
import com.shringara.interiors.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProductServiceCategoryFilterTest {
    private ProductRepository products;
    private CategoryRepository categories;
    private ProductService service;

    @BeforeEach
    void setUp() {
        products = mock(ProductRepository.class);
        categories = mock(CategoryRepository.class);
        service = new ProductService(products, categories, mock(OrderItemRepository.class));
    }

    @Test
    void parentFilterIncludesAllActiveDescendantLevelsAndPreservesOtherFilters() {
        Category root = category(17L, null, true);
        Category child = category(89L, root, true);
        Category grandchild = category(90L, child, true);
        when(categories.findAllByActiveTrueOrderByNameAsc()).thenReturn(List.of(root, child, grandchild));
        when(products.searchByCategoryIds(anyCollection(), eq(ProductStatus.ACTIVE), any(), any(), any(), any(), any(), any()))
                .thenReturn(new ArrayList<>());

        service.list(17L, true, "  fan  ", BigDecimal.valueOf(100), BigDecimal.valueOf(5000),
                true, true, false, "price-low");

        verify(products).searchByCategoryIds(eq(List.of(17L, 89L, 90L)), eq(ProductStatus.ACTIVE),
                eq("fan"), eq(BigDecimal.valueOf(100)), eq(BigDecimal.valueOf(5000)),
                eq(true), eq(true), eq(false));
        verify(products, never()).search(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void childFilterRemainsExactEvenWhenItHasChildren() {
        service.list(89L, false, null, null, null, null, null, null, "featured");

        verify(products).search(ProductStatus.ACTIVE, 89L, null, null, null, null, null, null);
        verifyNoInteractions(categories);
        verify(products, never()).searchByCategoryIds(anyCollection(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void includeDescendantsDefaultsToExistingExactCategoryBehavior() {
        service.list(17L, null, null, null, null, null, null, "featured");

        verify(products).search(ProductStatus.ACTIVE, 17L, null, null, null, null, null, null);
        verifyNoInteractions(categories);
    }

    @Test
    void inactiveOrUnknownParentDoesNotExpandToActiveChildren() {
        Category child = category(89L, category(17L, null, false), true);
        when(categories.findAllByActiveTrueOrderByNameAsc()).thenReturn(List.of(child));

        assertTrue(service.list(17L, true, null, null, null, null, null, null, "featured").isEmpty());

        verify(products, never()).searchByCategoryIds(anyCollection(), any(), any(), any(), any(), any(), any(), any());
        verify(products, never()).search(any(), any(), any(), any(), any(), any(), any(), any());
    }

    private static Category category(long id, Category parent, boolean active) {
        Category category = mock(Category.class);
        when(category.getId()).thenReturn(id);
        when(category.getParentCategory()).thenReturn(parent);
        when(category.isActive()).thenReturn(active);
        return category;
    }
}
