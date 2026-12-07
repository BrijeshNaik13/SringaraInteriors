package com.shringara.interiors.dto;
import jakarta.validation.constraints.*;
public record ReviewWriteRequest(@NotNull @Min(1) @Max(5) Integer rating,@NotBlank @Size(min=5,max=2000) String text) {}
