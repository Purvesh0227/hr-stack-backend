package com.hrstack.hr_stack.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ChatbotDtos {

    private ChatbotDtos() {}

    public record ChatMessage(
            @NotBlank String role,   // "user" or "model"
            @NotBlank String content
    ) {}

    public record ChatRequest(
            @NotBlank(message = "Question is required")
            @Size(max = 1000, message = "Question is too long")
            String question,
            List<ChatMessage> history,
            String currentPage
    ) {}

    public record ChatResponse(
            String answer,
            boolean relevant,
            int remainingCredits,
            long resetsAt
    ) {}
}