package com.shringara.interiors.controller;

import com.shringara.interiors.dto.AssistantChatRequest;
import com.shringara.interiors.dto.AssistantChatResponse;
import com.shringara.interiors.service.AssistantRateLimiter;
import com.shringara.interiors.service.GroqAssistantService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private final GroqAssistantService assistant;
    private final AssistantRateLimiter rateLimiter;

    public AssistantController(GroqAssistantService assistant, AssistantRateLimiter rateLimiter) {
        this.assistant = assistant;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/chat")
    public AssistantChatResponse chat(@Valid @RequestBody AssistantChatRequest request, HttpServletRequest servletRequest) {
        if (!rateLimiter.allow(servletRequest.getRemoteAddr())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "You have sent several messages. Please wait a minute and try again.");
        }
        return assistant.chat(request);
    }
}
