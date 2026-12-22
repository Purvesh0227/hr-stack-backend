package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.ChatbotDtos.ChatMessage;
import com.hrstack.hr_stack.dto.ChatbotDtos.ChatRequest;
import com.hrstack.hr_stack.dto.ChatbotDtos.ChatResponse;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.KnowledgeChunkRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.service.GeminiChatService.SupportTicketDraft;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatbotServiceTest {

    @Mock
    private GeminiEmbeddingService embeddingService;

    @Mock
    private GeminiChatService chatService;

    @Mock
    private KnowledgeChunkRepository chunkRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    private ChatbotService chatbotService;

    private final UUID ORG_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        chatbotService = new ChatbotService(
                embeddingService, chatService, chunkRepository,
                employeeRepository, organizationRepository);
        ReflectionTestUtils.setField(chatbotService, "threshold", 0.70);
        ReflectionTestUtils.setField(chatbotService, "topK", 3);
        ReflectionTestUtils.setField(chatbotService, "maxHistory", 10);
    }

    // ============================================================
    // Existing RAG tests (unchanged behavior)
    // ============================================================

    @Test
    void ask_whenHighSimilarity_callsGeminiAndReturnsRelevantAnswer() {
        String question = "How long is the attendance OTP valid?";
        String vector = "[0.1,0.2,0.3]";
        String chunkContent = "The attendance OTP is valid for 5 minutes.";
        String generated = "The attendance OTP is valid for 5 minutes.";

        when(embeddingService.embedAsVectorString(question)).thenReturn(vector);
        when(chunkRepository.findTopKSimilar(vector, 3, "EMPLOYEE"))
                .thenReturn(List.<Object[]>of(new Object[]{7L, chunkContent, "knowledge/knowledge.md", 0.95}));
        when(chatService.generateAnswer(eq(question), anyList(), anyList(), isNull(), eq("EMPLOYEE"))).thenReturn(generated);

        ChatResponse response = chatbotService.ask(new ChatRequest(question, List.of(), null));

        assertTrue(response.relevant());
        assertEquals(generated, response.answer());
        verify(chatService).generateAnswer(eq(question), anyList(), anyList(), isNull(), eq("EMPLOYEE"));
    }

    @Test
    void ask_whenLowSimilarity_returnsIrrelevantWithoutCallingGemini() {
        String question = "What is the weather today?";
        String vector = "[0.9,0.9,0.9]";

        when(embeddingService.embedAsVectorString(question)).thenReturn(vector);
        when(chunkRepository.findTopKSimilar(vector, 3, "EMPLOYEE"))
                .thenReturn(List.<Object[]>of(new Object[]{1L, "Some chunk", "knowledge/knowledge.md", 0.20}));

        ChatResponse response = chatbotService.ask(new ChatRequest(question, List.of(), null));

        assertFalse(response.relevant());
        assertEquals(ChatbotService.IRRELEVANT_MESSAGE, response.answer());
        verifyNoInteractions(chatService);
    }

    @Test
    void ask_whenRepositoryReturnsEmpty_returnsIrrelevantWithoutCallingGemini() {
        String question = "How long is the attendance OTP valid?";
        String vector = "[0.1,0.2,0.3]";

        when(embeddingService.embedAsVectorString(question)).thenReturn(vector);
        when(chunkRepository.findTopKSimilar(vector, 3, "EMPLOYEE")).thenReturn(List.of());

        ChatResponse response = chatbotService.ask(new ChatRequest(question, List.of(), null));

        assertFalse(response.relevant());
        assertEquals(ChatbotService.IRRELEVANT_MESSAGE, response.answer());
        verifyNoInteractions(chatService);
    }

    @Test
    void ask_whenGeminiReturnsIrrelevantFallback_marksNotRelevant() {
        String question = "How long is the attendance OTP valid?";
        String vector = "[0.1,0.2,0.3]";

        when(embeddingService.embedAsVectorString(question)).thenReturn(vector);
        when(chunkRepository.findTopKSimilar(vector, 3, "EMPLOYEE"))
                .thenReturn(List.<Object[]>of(new Object[]{7L, "chunk", "knowledge/knowledge.md", 0.90}));
        when(chatService.generateAnswer(eq(question), anyList(), anyList(), isNull(), eq("EMPLOYEE")))
                .thenReturn(ChatbotService.IRRELEVANT_MESSAGE);

        ChatResponse response = chatbotService.ask(new ChatRequest(question, List.of(), null));

        assertFalse(response.relevant());
        assertEquals(ChatbotService.IRRELEVANT_MESSAGE, response.answer());
    }

    @Test
    void ask_sanitizesHistoryAndCapsToMaxMessages() {
        String question = "And the QR code?";
        String vector = "[0.1,0.2,0.3]";

        when(embeddingService.embedAsVectorString(question)).thenReturn(vector);
        when(chunkRepository.findTopKSimilar(vector, 3, "EMPLOYEE"))
                .thenReturn(List.<Object[]>of(new Object[]{8L, "QR session valid for 5 minutes.", "knowledge/knowledge.md", 0.92}));
        when(chatService.generateAnswer(eq(question), anyList(), anyList(), isNull(), eq("EMPLOYEE"))).thenReturn("5 minutes");

        List<ChatMessage> history = List.of(
                new ChatMessage("user", "q1"),
                new ChatMessage("model", "a1"),
                new ChatMessage("user", "q2"),
                new ChatMessage("model", "a2"),
                new ChatMessage("user", "q3"),
                new ChatMessage("model", "a3"),
                new ChatMessage("user", "q4"),
                new ChatMessage("model", "a4"),
                new ChatMessage("user", "q5"),
                new ChatMessage("model", "a5"),
                new ChatMessage("user", "q6"),
                new ChatMessage("model", "a6")
        );

        chatbotService.ask(new ChatRequest(question, history, null));

        verify(chatService).generateAnswer(eq(question), anyList(), argThat(passed ->
                passed.size() == 10
                        && passed.get(0).content().equals("q2")
                        && passed.get(9).content().equals("a6")
        ), isNull(), eq("EMPLOYEE"));
    }

    @Test
    void ask_passesCurrentPageToGemini() {
        String question = "how do I do this?";
        String page = "/attendance";
        String augmented = "how do I do this? attendance";
        String vector = "[0.1,0.2,0.3]";

        when(embeddingService.embedAsVectorString(augmented)).thenReturn(vector);
        when(chunkRepository.findTopKSimilar(vector, 3, "EMPLOYEE"))
                .thenReturn(List.<Object[]>of(new Object[]{7L, "Attendance OTP valid 5 min.", "knowledge/knowledge.md", 0.95}));
        when(chatService.generateAnswer(eq(question), anyList(), anyList(), eq(page), eq("EMPLOYEE")))
                .thenReturn("On the Attendance page, enter the OTP and click Verify & Mark.");

        ChatResponse response = chatbotService.ask(new ChatRequest(question, List.of(), page));

        assertTrue(response.relevant());
        assertEquals("On the Attendance page, enter the OTP and click Verify & Mark.", response.answer());
        verify(chatService).generateAnswer(eq(question), anyList(), anyList(), eq(page), eq("EMPLOYEE"));
    }

    @Test
    void ask_employee_doesNotReceiveAdminOnlyChunks() {
        String question = "How to invite an admin";
        String vector = "[0.1,0.2,0.3]";

        when(embeddingService.embedAsVectorString(question)).thenReturn(vector);
        when(chunkRepository.findTopKSimilar(vector, 3, "EMPLOYEE")).thenReturn(List.of());

        ChatResponse response = chatbotService.ask(new ChatRequest(question, List.of(), null), "EMPLOYEE");

        assertFalse(response.relevant());
        assertEquals(ChatbotService.IRRELEVANT_MESSAGE, response.answer());
        verifyNoInteractions(chatService);
    }

    @Test
    void ask_admin_canRetrieveAdminChunks() {
        String question = "How to invite an admin";
        String vector = "[0.1,0.2,0.3]";

        when(embeddingService.embedAsVectorString(question)).thenReturn(vector);
        when(chunkRepository.findTopKSimilar(vector, 3, "ADMIN"))
                .thenReturn(List.<Object[]>of(new Object[]{9L, "## How to Invite an Admin...", "knowledge/knowledge.md", 0.92}));
        when(chatService.generateAnswer(eq(question), anyList(), anyList(), isNull(), eq("ADMIN")))
                .thenReturn("Open the Administrators page...");

        ChatResponse response = chatbotService.ask(new ChatRequest(question, List.of(), null), "ADMIN");

        assertTrue(response.relevant());
        verify(chatService).generateAnswer(eq(question), anyList(), anyList(), isNull(), eq("ADMIN"));
    }

    // ============================================================
    // TASK 087 — Live counts (no RAG, no Gemini)
    // ============================================================

    @Test
    void admin_asksEmployeeCount_answersFromDbWithLink() {
        when(employeeRepository.countByOrganizationIdAndRoleIgnoreCase(ORG_ID, "EMPLOYEE"))
                .thenReturn(5L);

        ChatResponse response = chatbotService.ask(
                new ChatRequest("how many employees do we have", List.of(), null),
                "ADMIN", ORG_ID);

        assertTrue(response.relevant());
        assertTrue(response.answer().contains("5 employees"));
        assertTrue(response.answer().contains("/employees"));
        verifyNoInteractions(chatService);
        verifyNoInteractions(embeddingService);
    }

    @Test
    void admin_asksAdminCount_answersFromDbWithLink() {
        when(employeeRepository.countByOrganizationIdAndRoleIgnoreCase(ORG_ID, "ADMIN"))
                .thenReturn(2L);

        ChatResponse response = chatbotService.ask(
                new ChatRequest("how many admins are there", List.of(), null),
                "ADMIN", ORG_ID);

        assertTrue(response.relevant());
        assertTrue(response.answer().contains("2 admins"));
        assertTrue(response.answer().contains("/admins"));
        verifyNoInteractions(chatService);
    }

    @Test
    void employee_asksEmployeeCount_isRefused() {
        ChatResponse response = chatbotService.ask(
                new ChatRequest("how many employees are there", List.of(), null),
                "EMPLOYEE", ORG_ID);

        assertTrue(response.relevant());
        assertTrue(response.answer().contains("EMPLOYEE"));
        assertTrue(response.answer().contains("cannot view"));
        verifyNoInteractions(chatService);
        verifyNoInteractions(employeeRepository);
    }

    @Test
    void systemAdmin_asksEmployeeCount_getsPlatformTotal() {
        when(employeeRepository.countByRole("EMPLOYEE")).thenReturn(25L);

        ChatResponse response = chatbotService.ask(
                new ChatRequest("how many employees", List.of(), null),
                "SYSTEM_ADMIN", null);

        assertTrue(response.relevant());
        assertTrue(response.answer().contains("25 employees"));
        assertTrue(response.answer().contains("all organizations"));
        verifyNoInteractions(chatService);
    }

    @Test
    void systemAdmin_asksOrganizationCount_getsTotal() {
        when(organizationRepository.count()).thenReturn(3L);

        ChatResponse response = chatbotService.ask(
                new ChatRequest("how many companies do we have", List.of(), null),
                "SYSTEM_ADMIN", null);

        assertTrue(response.relevant());
        assertTrue(response.answer().contains("3 organizations"));
        assertTrue(response.answer().contains("/organizations"));
        verifyNoInteractions(chatService);
    }

    @Test
    void admin_asksOrganizationCount_isRefused() {
        ChatResponse response = chatbotService.ask(
                new ChatRequest("how many organizations", List.of(), null),
                "ADMIN", ORG_ID);

        assertTrue(response.relevant());
        assertTrue(response.answer().contains("ADMIN"));
        assertTrue(response.answer().contains("cannot view"));
        verifyNoInteractions(chatService);
    }

    // ============================================================
    // TASK 086 — Support ticket template (Gemini-refined)
    // ============================================================

    @Test
    void supportIntent_buildsTicketTemplate_fromGeminiDraft() {
        String question = "my salary slip for November is missing";

        when(chatService.generateSupportTicket(question))
                .thenReturn(new SupportTicketDraft(
                        "Salary slip missing from Finance page",
                        "HIGH",
                        "I am unable to find my salary slip in the Finance section. "
                                + "I expected to see my November 2026 slip but it is not showing. "
                                + "Please check whether the slip was generated for my account."
                ));

        ChatResponse response = chatbotService.ask(
                new ChatRequest(question, List.of(), null, true),
                "EMPLOYEE", ORG_ID);

        assertTrue(response.relevant());
        assertNotNull(response.template());
        assertTrue(response.template().contains("Subject: Salary slip missing from Finance page"));
        assertTrue(response.template().contains("Priority: HIGH"));
        assertTrue(response.template().contains("Message:"));
        assertTrue(response.template().contains("unable to find my salary slip"));

        // Gemini chat service WAS called for the draft — but NOT for the RAG answer
        verify(chatService).generateSupportTicket(question);
        verify(chatService, never()).generateAnswer(anyString(), anyList(), anyList(), any(), anyString());
        verifyNoInteractions(embeddingService);
    }

    @Test
    void supportIntent_fallsBackWhenGeminiDraftFails() {
        String question = "my salary slip is missing";

        when(chatService.generateSupportTicket(question))
                .thenThrow(new RuntimeException("Gemini failed"));

        ChatResponse response = chatbotService.ask(
                new ChatRequest(question, List.of(), null, true),
                "EMPLOYEE", ORG_ID);

        assertTrue(response.relevant());
        assertNotNull(response.template());
        assertTrue(response.template().contains("Subject: Support request: my salary slip is missing"));
        assertTrue(response.template().contains("Priority: HIGH"));
        assertTrue(response.template().contains("Message:"));
        assertTrue(response.template().contains("Please look into this"));

        verify(chatService).generateSupportTicket(question);
        verifyNoInteractions(embeddingService);
    }

    @Test
    void supportIntent_withHowToQuestion_fallsThroughToRag() {
        when(embeddingService.embedAsVectorString(anyString())).thenReturn("[0.1,0.2,0.3]");
        when(chunkRepository.findTopKSimilar(any(), eq(3), eq("EMPLOYEE")))
                .thenReturn(List.<Object[]>of(new Object[]{7L, "chunk", "knowledge/knowledge.md", 0.95}));
        when(chatService.generateAnswer(anyString(), anyList(), anyList(), any(), eq("EMPLOYEE")))
                .thenReturn("To submit a support ticket, open /support...");

        ChatResponse response = chatbotService.ask(
                new ChatRequest("how to submit a support ticket", List.of(), null, true),
                "EMPLOYEE", ORG_ID);

        assertTrue(response.relevant());
        assertNull(response.template());
        verify(chatService).generateAnswer(anyString(), anyList(), anyList(), any(), eq("EMPLOYEE"));
        verify(chatService, never()).generateSupportTicket(anyString());
    }
}