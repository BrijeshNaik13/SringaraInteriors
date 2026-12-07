package com.shringara.interiors.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryWriteRequest(
        @NotBlank @Size(max=100) String name,
        @Size(max=4000) String description,
        @NotBlank @Size(max=2048) String imageUrl) {}
