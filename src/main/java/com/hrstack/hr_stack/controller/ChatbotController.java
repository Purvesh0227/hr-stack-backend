package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.ChatbotDtos.ChatRequest;
import com.hrstack.hr_stack.dto.ChatbotDtos.ChatResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.security.ChatbotRateLimiter;
import com.hrstack.hr_stack.service.ChatbotService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/employee/chatbot")
@Tag(name = "Chatbot")
@SecurityRequirement(name = "bearerAuth")
public class ChatbotController {

    private final ChatbotService chatbotService;
    private final ChatbotRateLimiter rateLimiter;
    private final EmployeeRepository employeeRepository;

    public ChatbotController(ChatbotService chatbotService,
                             ChatbotRateLimiter rateLimiter,
                             EmployeeRepository employeeRepository) {
        this.chatbotService = chatbotService;
        this.rateLimiter = rateLimiter;
        this.employeeRepository = employeeRepository;
    }

    @PostMapping("/ask")
    public ResponseEntity<ChatResponse> ask(
            Authentication authentication,
            @Valid @RequestBody ChatRequest request) {

        String userKey = authentication.getName().toLowerCase();

        // Consume one credit; throws BadRequestException when credits are exhausted.
        int remainingCredits = rateLimiter.consumeCredit(userKey);
        long resetsAt = rateLimiter.getResetsAt(userKey);

        String role = extractRole(authentication);
        UUID orgId = resolveOrgId(authentication);

        ChatResponse response = chatbotService.ask(request, role, orgId);

        ChatResponse withCredits = new ChatResponse(
                response.answer(),
                response.relevant(),
                remainingCredits,
                resetsAt
        );
        return ResponseEntity.ok(withCredits);
    }

    @GetMapping("/credits")
    public ResponseEntity<CreditsResponse> credits(Authentication authentication) {
        String userKey = authentication.getName().toLowerCase();
        return ResponseEntity.ok(new CreditsResponse(
                rateLimiter.getRemainingCredits(userKey),
                rateLimiter.getMaxCredits(),
                rateLimiter.getWindowSeconds(),
                rateLimiter.getResetsAt(userKey)
        ));
    }

    private String extractRole(Authentication authentication) {
        if (authentication == null || authentication.getAuthorities() == null) {
            return "EMPLOYEE";
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String a = authority.getAuthority();
            if (a == null) continue;
            String upper = a.toUpperCase();
            if (upper.startsWith("ROLE_")) {
                String role = upper.substring(5);
                if (role.equals("ADMIN") || role.equals("EMPLOYEE") || role.equals("SYSTEM_ADMIN")) {
                    return role;
                }
            }
        }
        return "EMPLOYEE";
    }

    private UUID resolveOrgId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        try {
            return employeeRepository.findByEmailIgnoreCase(authentication.getName())
                    .map(Employee::getOrganizationId)
                    .orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    public record CreditsResponse(int remainingCredits, int maxCredits, long windowSeconds, long resetsAt) {}
}