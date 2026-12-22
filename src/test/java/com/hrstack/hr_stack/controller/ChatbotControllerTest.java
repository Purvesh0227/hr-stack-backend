package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.ChatbotDtos.ChatResponse;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.security.ChatbotRateLimiter;
import com.hrstack.hr_stack.security.JwtService;
import com.hrstack.hr_stack.service.ChatbotService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ChatbotController.class)
@TestPropertySource(properties = {
        "chatbot.credits.max=100",
        "chatbot.credits.window-seconds=3600",
        "app.knowledge.seed.enabled=false",
        "gemini.api.key=test-key"
})
class ChatbotControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatbotService chatbotService;

    @MockitoBean
    private ChatbotRateLimiter rateLimiter;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private EmployeeRepository employeeRepository;

    @MockitoBean
    private OrganizationRepository organizationRepository;

    private String body(String question) {
        String escaped = question == null ? ""
                : question.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"question\":\"" + escaped + "\",\"history\":[]}";
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void ask_validRequest_returns200AndAnswer() throws Exception {
        when(rateLimiter.consumeCredit(anyString())).thenReturn(4);
        when(rateLimiter.getResetsAt(anyString())).thenReturn(0L);
        when(chatbotService.ask(any(), anyString(), any()))
                .thenReturn(new ChatResponse(
                        "The attendance OTP is valid for 5 minutes.", true, 0, 0L, null));

        mockMvc.perform(post("/employee/chatbot/ask")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("How long is the attendance OTP valid?")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("The attendance OTP is valid for 5 minutes."))
                .andExpect(jsonPath("$.relevant").value(true))
                .andExpect(jsonPath("$.remainingCredits").value(4));
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void ask_irrelevantAnswer_returnsRelevantFalse() throws Exception {
        when(rateLimiter.consumeCredit(anyString())).thenReturn(3);
        when(rateLimiter.getResetsAt(anyString())).thenReturn(0L);
        when(chatbotService.ask(any(), anyString(), any()))
                .thenReturn(new ChatResponse(
                        "This question is irrelevant to HRStack; I cannot answer it.",
                        false, 0, 0L, null));

        mockMvc.perform(post("/employee/chatbot/ask")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("What is the weather today?")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relevant").value(false))
                .andExpect(jsonPath("$.remainingCredits").value(3));
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void ask_supportTemplate_returnsTemplateField() throws Exception {
        when(rateLimiter.consumeCredit(anyString())).thenReturn(2);
        when(rateLimiter.getResetsAt(anyString())).thenReturn(0L);
        when(chatbotService.ask(any(), anyString(), any()))
                .thenReturn(new ChatResponse(
                        "Here is a ticket template you can paste into the support form.",
                        true, 0, 0L,
                        "Subject: Salary slip missing\nPriority: HIGH\nMessage:\nI cannot find my salary slip."));

        mockMvc.perform(post("/employee/chatbot/ask")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("my salary slip is missing")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.template").value(org.hamcrest.Matchers.containsString("Subject: Salary slip missing")))
                .andExpect(jsonPath("$.template").value(org.hamcrest.Matchers.containsString("Priority: HIGH")));
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void ask_blankQuestion_returns400() throws Exception {
        mockMvc.perform(post("/employee/chatbot/ask")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void ask_missingQuestionField_returns400() throws Exception {
        mockMvc.perform(post("/employee/chatbot/ask")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"history\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ask_withoutAuthentication_isRejected() throws Exception {
        mockMvc.perform(post("/employee/chatbot/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("How long is the attendance OTP valid?")))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(username = "emp@example.com", roles = "EMPLOYEE")
    void ask_employeeRoleIsPassedToService() throws Exception {
        when(rateLimiter.consumeCredit(anyString())).thenReturn(2);
        when(rateLimiter.getResetsAt(anyString())).thenReturn(0L);
        when(chatbotService.ask(any(), anyString(), any()))
                .thenReturn(new ChatResponse(
                        "This question is irrelevant to HRStack; I cannot answer it.",
                        false, 0, 0L, null));

        mockMvc.perform(post("/employee/chatbot/ask")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("how to invite an admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relevant").value(false))
                .andExpect(jsonPath("$.remainingCredits").value(2));
    }
}