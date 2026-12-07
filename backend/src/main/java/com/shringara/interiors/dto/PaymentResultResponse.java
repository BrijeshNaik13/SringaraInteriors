package com.shringara.interiors.dto;

public record PaymentResultResponse(String status, String message, String razorpayPaymentId, OrderResponse order) {
    public PaymentResultResponse(String status, String message, String razorpayPaymentId) {
        this(status, message, razorpayPaymentId, null);
    }
}
