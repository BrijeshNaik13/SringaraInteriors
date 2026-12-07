package com.shringara.interiors.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(
        @NotBlank @Pattern(regexp = "order_[A-Za-z0-9]+") String razorpayOrderId,
        @NotBlank @Size(max = 150) String recipientName,
        @NotBlank @Pattern(regexp = "[0-9+()\\- ]{7,32}") String phone,
        @NotBlank @Size(max = 255) String addressLine1,
        @Size(max = 255) String addressLine2,
        @NotBlank @Size(max = 100) String city,
        @Size(max = 100) String region,
        @NotBlank @Size(max = 32) String postalCode,
        @NotBlank @Pattern(regexp = "[A-Z]{2}") String countryCode) {}
