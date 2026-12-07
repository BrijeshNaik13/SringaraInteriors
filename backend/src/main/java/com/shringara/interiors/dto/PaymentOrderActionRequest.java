package com.shringara.interiors.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PaymentOrderActionRequest(
        @NotBlank @Pattern(regexp = "order_[A-Za-z0-9]+") String razorpayOrderId) {}
