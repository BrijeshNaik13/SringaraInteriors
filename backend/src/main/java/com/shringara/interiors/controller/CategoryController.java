package com.shringara.interiors.controller;

import com.shringara.interiors.dto.CategoryResponse;
import com.shringara.interiors.repository.CategoryRepository;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.repository.ProductRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {
    private final CategoryRepository categories;
    private final ProductRepository products;
    public CategoryController(CategoryRepository categories, ProductRepository products) { this.categories = categories; this.products = products; }
    @GetMapping public List<CategoryResponse> list() { return categories.findAllByActiveTrueOrderByNameAsc().stream().map(c -> new CategoryResponse(c.getId(), c.getName(), c.getDescription(), c.getImageUrl(), products.countByCategoryIdAndStatus(c.getId(), ProductStatus.ACTIVE))).toList(); }
}
