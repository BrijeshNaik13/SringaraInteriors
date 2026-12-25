package com.shringara.interiors.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import java.util.List;

public record CreatePaymentOrderRequest(
        @NotEmpty @Size(max = 50) List<@Valid CartLineRequest> items,
        @Size(max=40) String couponCode,
        @Pattern(regexp = "[A-Za-z0-9_-]{8,64}") String idempotencyKey) {
    public CreatePaymentOrderRequest(List<@Valid CartLineRequest> items, String couponCode) { this(items, couponCode, null); }
    public CreatePaymentOrderRequest(List<@Valid CartLineRequest> items) { this(items, null, null); }
}
