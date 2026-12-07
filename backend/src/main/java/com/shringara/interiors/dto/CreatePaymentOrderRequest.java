package com.shringara.interiors.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreatePaymentOrderRequest(
        @NotEmpty @Size(max = 50) List<@Valid CartLineRequest> items,
        @Size(max=40) String couponCode) {
    public CreatePaymentOrderRequest(List<@Valid CartLineRequest> items) { this(items, null); }
}
