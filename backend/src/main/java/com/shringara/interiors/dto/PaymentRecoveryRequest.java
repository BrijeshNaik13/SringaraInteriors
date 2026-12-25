package com.shringara.interiors.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;

public record PaymentRecoveryRequest(
        @Pattern(regexp = "order_[A-Za-z0-9]+") String razorpayOrderId,
        @Positive Long paymentAttemptId,
        @NotNull @Valid PaymentDeliveryRequest delivery) {
    public PaymentRecoveryRequest(String razorpayOrderId, PaymentDeliveryRequest delivery) {
        this(razorpayOrderId, null, delivery);
    }
}
