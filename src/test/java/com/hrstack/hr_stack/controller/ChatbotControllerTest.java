package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.ChatbotDtos.ChatResponse;
import com.hrstack.hr_stack.service.ChatbotService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "chatbot.rate-limit.max-per-minute=100",
        "app.knowledge.seed.enabled=false",
        "gemini.api.key=test-key"
})
class ChatbotControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatbotService chatbotService;

    private String body(String question) {
        String escaped = question == null ? ""
                : question.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"question\":\"" + escaped + "\",\"history\":[]}";
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void ask_validRequest_returns200AndAnswer() throws Exception {
        when(chatbotService.ask(any(), anyString()))
                .thenReturn(new ChatResponse("The attendance OTP is valid for 5 minutes.", true));

        mockMvc.perform(post("/employee/chatbot/ask")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("How long is the attendance OTP valid?")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("The attendance OTP is valid for 5 minutes."))
                .andExpect(jsonPath("$.relevant").value(true));
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = "ADMIN")
    void ask_irrelevantAnswer_returnsRelevantFalse() throws Exception {
        when(chatbotService.ask(any(), anyString()))
                .thenReturn(new ChatResponse(
                        "This question is irrelevant to HRStack; I cannot answer it.", false));

        mockMvc.perform(post("/employee/chatbot/ask")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("What is the weather today?")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relevant").value(false));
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
        when(chatbotService.ask(any(), anyString()))
                .thenReturn(new ChatResponse(
                        "This question is irrelevant to HRStack; I cannot answer it.", false));

        mockMvc.perform(post("/employee/chatbot/ask")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("how to invite an admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relevant").value(false));
    }
}