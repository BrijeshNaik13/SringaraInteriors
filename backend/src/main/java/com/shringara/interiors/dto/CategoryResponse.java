package com.shringara.interiors.dto;

import java.util.List;

public record CategoryResponse(Long id, String name, String description, String imageUrl, long productCount,
                               Long parentCategoryId, List<CategoryResponse> subcategories) {
    public CategoryResponse {
        subcategories = subcategories == null ? List.of() : List.copyOf(subcategories);
    }
}
