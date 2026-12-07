package com.shringara.interiors.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CartLineRequest(
        @NotNull @Positive Long productId,
        @Min(1) @Max(1000) int quantity) {}
