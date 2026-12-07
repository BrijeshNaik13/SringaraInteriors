package com.shringara.interiors.dto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
public record CouponValidationRequest(@NotBlank @Size(max=40) String code,@NotEmpty @Size(max=50) List<@Valid CartLineRequest> items) {}
