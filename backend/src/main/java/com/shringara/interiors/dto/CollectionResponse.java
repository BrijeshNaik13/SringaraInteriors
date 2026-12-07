package com.shringara.interiors.dto;

import java.time.Instant;
import java.util.List;
public record CollectionResponse(Long id, String name, String description, String imageUrl, int displayOrder,
                                 boolean active, List<Long> productIds, Instant createdAt) {}
