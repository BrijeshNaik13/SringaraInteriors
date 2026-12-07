package com.shringara.interiors.dto;

import java.math.BigDecimal;

public record OrderItemResponse(Long orderItemId, Long productId, String productName, String category, String sku,
                                String imageUrl, int quantity, BigDecimal unitPrice, BigDecimal itemTotal) {}
