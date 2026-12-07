package com.shringara.interiors.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderPaymentResponse(String method, String status, String paymentId,
                                   String razorpayOrderId, BigDecimal amountPaid,
                                   String currency, Instant paidAt) {}
