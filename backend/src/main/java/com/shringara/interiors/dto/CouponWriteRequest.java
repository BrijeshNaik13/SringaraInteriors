package com.shringara.interiors.dto;
import com.shringara.interiors.entity.DiscountType;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
public record CouponWriteRequest(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{3,40}") String code,
 @NotBlank @Size(max=255) String description,@NotNull DiscountType discountType,
 @NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal discountValue,
 @NotNull @DecimalMin("0.00") @Digits(integer=10,fraction=2) BigDecimal minimumOrderAmount,
 @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal maximumDiscountAmount,
 @NotNull LocalDate startsOn,@NotNull LocalDate expiresOn,@Min(1) Integer usageLimit,
 @Min(1) @Max(1000) int perCustomerLimit,boolean active) {}
