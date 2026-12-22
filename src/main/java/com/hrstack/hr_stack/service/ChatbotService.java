package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.ChatbotDtos.ChatMessage;
import com.hrstack.hr_stack.dto.ChatbotDtos.ChatRequest;
import com.hrstack.hr_stack.dto.ChatbotDtos.ChatResponse;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.KnowledgeChunkRepository;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import com.hrstack.hr_stack.service.GeminiChatService.SupportTicketDraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ChatbotService {

    private static final Logger log = LoggerFactory.getLogger(ChatbotService.class);

    public static final String IRRELEVANT_MESSAGE =
            "This question is irrelevant to HRStack; I cannot answer it.";

    private static final String DEFAULT_ROLE = "EMPLOYEE";

    private final GeminiEmbeddingService embeddingService;
    private final GeminiChatService chatService;
    private final KnowledgeChunkRepository chunkRepository;
    private final EmployeeRepository employeeRepository;
    private final OrganizationRepository organizationRepository;

    @Value("${chatbot.similarity.threshold:0.70}")
    private double threshold;

    @Value("${chatbot.top-k:3}")
    private int topK;

    @Value("${chatbot.history.max-messages:10}")
    private int maxHistory;

    public ChatbotService(GeminiEmbeddingService embeddingService,
                          GeminiChatService chatService,
                          KnowledgeChunkRepository chunkRepository,
                          EmployeeRepository employeeRepository,
                          OrganizationRepository organizationRepository) {
        this.embeddingService = embeddingService;
        this.chatService = chatService;
        this.chunkRepository = chunkRepository;
        this.employeeRepository = employeeRepository;
        this.organizationRepository = organizationRepository;
    }

    public ChatResponse ask(ChatRequest request) {
        return ask(request, DEFAULT_ROLE, null);
    }

    public ChatResponse ask(ChatRequest request, String role) {
        return ask(request, role, null);
    }

    public ChatResponse ask(ChatRequest request, String role, UUID orgId) {
        String safeRole = normalizeRole(role);
        String question = request.question().trim();
        String currentPage = request.currentPage();

        // Short-circuit: "where am I / which page" style questions answer
        // directly from the current page without RAG.
        if (currentPage != null && !currentPage.isBlank()) {
            String q = question.toLowerCase().trim();
            boolean asksPage = q.equals("where am i")
                    || q.contains("which page")
                    || q.contains("current page")
                    || q.contains("what page")
                    || q.contains("on which page");
            if (asksPage) {
                return new ChatResponse(
                        "You are currently on the " + pageLabel(currentPage)
                                + " page (" + currentPage + ").",
                        true, 0, 0L, null);
            }
        }

        // Short-circuit: support-intent flag → build a ticket template from
        // the user's problem description (TASK 086).
        if (Boolean.TRUE.equals(request.supportIntent())) {
            ChatResponse supportTemplate = buildSupportTemplate(question);
            if (supportTemplate != null) {
                return supportTemplate;
            }
        }

        // Short-circuit: live count questions ("how many employees") answer
        // directly from the DB without RAG.
        ChatResponse countAnswer = tryAnswerCount(question, safeRole, orgId);
        if (countAnswer != null) {
            return countAnswer;
        }

        // Augment the retrieval query with the page name so vague questions
        // like "how do i do this" retrieve chunks for the current page.
        String retrievalQuery = question;
        if (currentPage != null && !currentPage.isBlank()) {
            String pageKeyword = currentPage.replace("/", " ").trim();
            if (!pageKeyword.isBlank()) {
                retrievalQuery = question + " " + pageKeyword;
            }
        }

        log.info("Question='{}' page='{}' role='{}' retrievalQuery='{}'",
                question, currentPage, safeRole, retrievalQuery);

        String questionVector = embeddingService.embedAsVectorString(retrievalQuery);
        List<Object[]> rows = chunkRepository.findTopKSimilar(questionVector, topK, safeRole);

        for (Object[] row : rows) {
            String preview = ((String) row[1]);
            preview = preview.substring(0, Math.min(60, preview.length()));
            log.info("Retrieved id={} sim={} preview={}", row[0], row[3], preview);
        }

        if (rows.isEmpty()) {
            log.warn("Knowledge base returned no rows for role {} — is it seeded?", safeRole);
            return new ChatResponse(IRRELEVANT_MESSAGE, false, 0, 0L, null);
        }

        double bestSimilarity = toDouble(rows.get(0)[3]);
        if (bestSimilarity < threshold) {
            log.info("Irrelevant question (best similarity {}). Skipping Gemini.", bestSimilarity);
            return new ChatResponse(IRRELEVANT_MESSAGE, false, 0, 0L, null);
        }

        List<String> chunks = new ArrayList<>();
        for (Object[] row : rows) {
            double sim = toDouble(row[3]);
            if (sim >= threshold) {
                chunks.add((String) row[1]); // content
            }
        }
        if (chunks.isEmpty()) {
            return new ChatResponse(IRRELEVANT_MESSAGE, false, 0, 0L, null);
        }

        List<ChatMessage> history = sanitizeHistory(request.history());
        String answer = chatService.generateAnswer(question, chunks, history, currentPage, safeRole);

        boolean relevant = !IRRELEVANT_MESSAGE.equals(answer);
        return new ChatResponse(answer, relevant, 0, 0L, null);
    }

    /**
     * TASK 086 — when the user is in "support intent" mode, refine their
     * problem description into a polished ticket via Gemini.
     * Falls back to a simple echo template if Gemini fails.
     * Returns null for "how to" questions so they go to normal RAG.
     */
    private ChatResponse buildSupportTemplate(String question) {
        String q = question.toLowerCase().trim();

        // "How to ..." questions are not ticket reports — let RAG answer them.
        boolean isHowTo = q.startsWith("how to")
                || q.startsWith("how do")
                || q.startsWith("how can")
                || q.startsWith("what is")
                || q.startsWith("where is");
        if (isHowTo) {
            return null;
        }

        String template;

        try {
            SupportTicketDraft draft = chatService.generateSupportTicket(question);
            template = "Subject: " + draft.subject() + "\n"
                    + "Priority: " + draft.priority() + "\n"
                    + "Message:\n" + draft.description();
        } catch (Exception e) {
            log.warn("Gemini support-ticket generation failed, using fallback: {}", e.getMessage());

            String cleanQuestion = question.replaceAll("\\s+", " ").trim();
            String subjectBody = cleanQuestion.length() > 80
                    ? cleanQuestion.substring(0, 80) + "…"
                    : cleanQuestion;
            String subject = "Support request: " + subjectBody;

            boolean urgent = q.contains("urgent") || q.contains("not working")
                    || q.contains("broken") || q.contains("can't")
                    || q.contains("cannot") || q.contains("error")
                    || q.contains("failed") || q.contains("down");
            boolean high = urgent || q.contains("missing") || q.contains("blocked");
            String priority = urgent ? "URGENT" : (high ? "HIGH" : "MEDIUM");

            template = "Subject: " + subject + "\n"
                    + "Priority: " + priority + "\n"
                    + "Message:\n" + cleanQuestion
                    + "\n\nPlease look into this and let me know the next steps.";
        }

        return new ChatResponse(
                "Here is a ticket template you can paste into the support form. "
                        + "Click Copy, switch to the support tab, and paste it into the Subject, Priority, and Message fields.",
                true, 0, 0L, template);
    }

    /**
     * Detect count questions ("how many employees", "number of admins",
     * "how many organizations") and answer from the DB without RAG.
     * Returns null if the question is not a count question.
     */
    private ChatResponse tryAnswerCount(String question, String role, UUID orgId) {
        String q = question.toLowerCase().trim();

        boolean asksCount = q.contains("how many")
                || q.contains("number of")
                || q.contains("total")
                || q.contains("count");
        if (!asksCount) {
            return null;
        }

        boolean asksEmployee = q.contains("employee") || q.contains("employees");
        boolean asksAdmin = q.contains("admin") || q.contains("admins");
        boolean asksOrg = q.contains("organization") || q.contains("organizations")
                || q.contains("company") || q.contains("companies");

        if (!asksEmployee && !asksAdmin && !asksOrg) {
            return null;
        }

        // EMPLOYEE cannot see any counts
        if ("EMPLOYEE".equals(role)) {
            return new ChatResponse(
                    "Your role (EMPLOYEE) cannot view employee, admin, or company counts.",
                    true, 0, 0L, null);
        }

        if (asksOrg) {
            if (!"SYSTEM_ADMIN".equals(role)) {
                return new ChatResponse(
                        "Your role (" + role + ") cannot view company counts.",
                        true, 0, 0L, null);
            }
            long total = organizationRepository.count();
            return new ChatResponse(
                    "There " + (total == 1 ? "is " : "are ") + total
                            + " organization" + (total == 1 ? "" : "s")
                            + " in HRStack.\n\n[Go to Organizations](/organizations)",
                    true, 0, 0L, null);
        }

        if ("SYSTEM_ADMIN".equals(role)) {
            if (asksEmployee) {
                long total = employeeRepository.countByRole("EMPLOYEE");
                return new ChatResponse(
                        "There " + (total == 1 ? "is " : "are ") + total
                                + " employee" + (total == 1 ? "" : "s")
                                + " across all organizations.\n\n[Go to Organizations](/organizations)",
                        true, 0, 0L, null);
            }
            if (asksAdmin) {
                long total = employeeRepository.countByRole("ADMIN");
                return new ChatResponse(
                        "There " + (total == 1 ? "is " : "are ") + total
                                + " admin" + (total == 1 ? "" : "s")
                                + " across all organizations.\n\n[Go to Organizations](/organizations)",
                        true, 0, 0L, null);
            }
        }

        // ADMIN: org-scoped counts
        if (orgId == null) {
            return null; // fall through to RAG if we can't determine the org
        }

        if (asksEmployee) {
            long total = employeeRepository.countByOrganizationIdAndRoleIgnoreCase(orgId, "EMPLOYEE");
            return new ChatResponse(
                    "Your organization has " + total
                            + " employee" + (total == 1 ? "" : "s")
                            + ".\n\n[Go to Employees](/employees)",
                    true, 0, 0L, null);
        }
        if (asksAdmin) {
            long total = employeeRepository.countByOrganizationIdAndRoleIgnoreCase(orgId, "ADMIN");
            return new ChatResponse(
                    "Your organization has " + total
                            + " admin" + (total == 1 ? "" : "s")
                            + ".\n\n[Go to Administrators](/admins)",
                    true, 0, 0L, null);
        }

        return null;
    }

    private String normalizeRole(String role) {
        if (role == null || role.isBlank()) return DEFAULT_ROLE;
        String r = role.trim().toUpperCase();
        if (r.startsWith("ROLE_")) r = r.substring(5);
        if (!r.equals("ADMIN") && !r.equals("EMPLOYEE") && !r.equals("SYSTEM_ADMIN")) {
            return DEFAULT_ROLE;
        }
        return r;
    }

    private List<ChatMessage> sanitizeHistory(List<ChatMessage> history) {
        if (history == null || history.isEmpty()) return List.of();

        List<ChatMessage> clean = new ArrayList<>();
        for (ChatMessage m : history) {
            if (m == null || m.content() == null || m.content().isBlank()) continue;
            String role = "model".equalsIgnoreCase(m.role()) ? "model" : "user";
            clean.add(new ChatMessage(role, m.content().trim()));
        }
        if (clean.size() > maxHistory) {
            return clean.subList(clean.size() - maxHistory, clean.size());
        }
        return clean;
    }

    private double toDouble(Object o) {
        if (o == null) return 0.0;
        if (o instanceof Number n) return n.doubleValue();
        return Double.parseDouble(o.toString());
    }

    private String pageLabel(String path) {
        String last = path;
        int idx = path.lastIndexOf('/');
        if (idx >= 0 && idx < path.length() - 1) {
            last = path.substring(idx + 1);
        }
        String[] words = last.split("[-_/]");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isBlank()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0)))
                    .append(w.substring(1));
        }
        return sb.length() > 0 ? sb.toString() : "current";
    }
}