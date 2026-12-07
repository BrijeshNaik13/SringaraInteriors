package com.shringara.interiors.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VerifyPaymentRequest(
        @NotBlank @Pattern(regexp = "order_[A-Za-z0-9]+") String razorpayOrderId,
        @NotBlank @Pattern(regexp = "pay_[A-Za-z0-9]+") String razorpayPaymentId,
        @NotBlank @Pattern(regexp = "[A-Fa-f0-9]{64}") String razorpaySignature,
        @NotBlank @Size(max = 2048) String verificationToken,
        @NotNull @Valid PaymentDeliveryRequest delivery) {}
