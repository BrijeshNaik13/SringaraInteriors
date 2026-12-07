package com.shringara.interiors.dto;
import jakarta.validation.constraints.*;
import java.time.Instant;
public record BannerWriteRequest(@NotBlank @Size(max=160) String title,@Size(max=300) String subtitle,
 @NotBlank @Size(max=2048) String imageUrl,@NotBlank @Size(max=60) String buttonText,
 @NotBlank @Size(max=2048) String destinationUrl,@Min(1) int displayOrder,Instant startsAt,Instant endsAt,boolean active) {}
