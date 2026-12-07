package com.shringara.interiors.dto;

import com.shringara.interiors.entity.ProductStatus;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record ProductWriteRequest(@NotNull Long categoryId,
                                 @NotBlank @Size(max = 64) String sku,
                                 @NotBlank @Size(max = 200) String name,
                                 @NotBlank String description,
                                 @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal price,
                                 @NotNull @PositiveOrZero Integer stock,
                                 @NotNull @DecimalMin("0.0") @DecimalMax("5.0") @Digits(integer = 1, fraction = 1) BigDecimal rating,
                                 @NotBlank @Size(max = 255) String material,
                                 @NotBlank @Size(max = 255) String dimensions,
                                 @NotBlank String careInstructions,
                                 boolean isNew,
                                 boolean isFeatured,
                                 @NotEmpty @Size(max = 10) List<@NotBlank @Size(max = 2048) String> images,
                                 ProductStatus status) {}
