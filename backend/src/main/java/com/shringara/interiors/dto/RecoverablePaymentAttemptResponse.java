package com.shringara.interiors.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record RecoverablePaymentAttemptResponse(
        Long paymentAttemptId,
        String razorpayOrderId,
        String status,
        BigDecimal amount,
        String currency,
        Instant createdAt) {}
