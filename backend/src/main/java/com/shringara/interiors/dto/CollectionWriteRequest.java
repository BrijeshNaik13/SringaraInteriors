package com.shringara.interiors.dto;
import jakarta.validation.constraints.*;
import java.util.List;
public record CollectionWriteRequest(@NotBlank @Size(max=120) String name,@NotBlank @Size(max=5000) String description,
 @NotBlank @Size(max=2048) String imageUrl,@Min(1) int displayOrder,boolean active,@Size(max=100) List<@Positive Long> productIds) {}
