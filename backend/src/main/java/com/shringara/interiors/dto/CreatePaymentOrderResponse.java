package com.shringara.interiors.dto;

public record CreatePaymentOrderResponse(
        String keyId,
        String razorpayOrderId,
        long amount,
        String currency,
        long subtotal,
        long delivery,
        long discount,
        String couponCode,
        String verificationToken) {}
