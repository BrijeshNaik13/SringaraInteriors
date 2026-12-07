package com.shringara.interiors.dto;

import java.math.BigDecimal;

public record PurchasedItemSnapshot(Long productId, String productName, String sku,
                                    BigDecimal unitPrice, int quantity) {}
