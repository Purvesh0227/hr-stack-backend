package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.ChatbotDtos.ChatRequest;
import com.hrstack.hr_stack.dto.ChatbotDtos.ChatResponse;
import com.hrstack.hr_stack.security.ChatbotRateLimiter;
import com.hrstack.hr_stack.service.ChatbotService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/employee/chatbot")
@Tag(name = "Chatbot")
@SecurityRequirement(name = "bearerAuth")
public class ChatbotController {

    private final ChatbotService chatbotService;
    private final ChatbotRateLimiter rateLimiter;

    public ChatbotController(ChatbotService chatbotService,
                             ChatbotRateLimiter rateLimiter) {
        this.chatbotService = chatbotService;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/ask")
    public ResponseEntity<ChatResponse> ask(
            Authentication authentication,
            @Valid @RequestBody ChatRequest request) {

        String userKey = authentication.getName().toLowerCase();
        rateLimiter.checkAllowed(userKey);

        ChatResponse response = chatbotService.ask(request);
        return ResponseEntity.ok(response);
    }
}