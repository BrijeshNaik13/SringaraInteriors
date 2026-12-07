package com.shringara.interiors.dto;
import com.shringara.interiors.entity.ReviewStatus;
import jakarta.validation.constraints.NotNull;
public record ReviewStatusRequest(@NotNull ReviewStatus status) {}
