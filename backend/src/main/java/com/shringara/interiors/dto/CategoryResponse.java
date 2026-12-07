package com.shringara.interiors.dto;

public record CategoryResponse(Long id, String name, String description, String imageUrl, long productCount) {}
