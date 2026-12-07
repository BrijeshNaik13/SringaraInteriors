package com.shringara.interiors.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderSummaryResponse(Long orderId, Instant orderDate, String status,
                                   int itemCount, BigDecimal totalAmount, String currency,
                                   String paymentStatus, OrderPreviewResponse preview) {}
