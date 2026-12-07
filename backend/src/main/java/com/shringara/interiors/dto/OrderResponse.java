package com.shringara.interiors.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(Long orderId, Instant orderDate, String status,
                            BigDecimal subtotal, BigDecimal deliveryAmount,
                            BigDecimal discountAmount, BigDecimal taxAmount,
                            BigDecimal totalAmount, String currency, String paymentStatus,
                            OrderDeliveryResponse deliveryAddress, OrderPaymentResponse payment,
                            Instant estimatedDeliveryStart, Instant estimatedDeliveryEnd,
                            int itemCount, List<OrderItemResponse> items, String deliveryStatus,
                            String trackingNumber, String courierName, Instant estimatedDeliveryAt) {}
