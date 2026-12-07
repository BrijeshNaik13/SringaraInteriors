package com.shringara.interiors.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AssistantChatRequest(
        @NotBlank @Size(max = 1200) String message,
        @Valid @Size(max = 6) List<ChatTurn> history) {
    public record ChatTurn(
            @NotBlank @Size(max = 1200) String role,
            @NotBlank @Size(max = 4000) String content) {}
}
