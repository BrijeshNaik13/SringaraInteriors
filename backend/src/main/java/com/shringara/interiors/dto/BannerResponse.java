package com.shringara.interiors.dto;
import java.time.Instant;
public record BannerResponse(Long id,String title,String subtitle,String imageUrl,String buttonText,String destinationUrl,
 int displayOrder,Instant startsAt,Instant endsAt,boolean active,Instant createdAt) {}
