package com.shringara.interiors.dto;

import java.math.BigDecimal;
import java.util.List;
import com.shringara.interiors.entity.ProductStatus;

public record ProductResponse(Long id, String sku, String name, Long categoryId, String category,
                              String description, BigDecimal price, BigDecimal rating, int stock,
                              List<String> images, String material, String dimensions,
                              String careInstructions, boolean isNew, boolean isFeatured,
                              ProductStatus status) {}
