package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.repository.KnowledgeChunkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Component
public class KnowledgeSeederService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeSeederService.class);

    private static final String KNOWLEDGE_FILE = "knowledge/knowledge.md";

    /** Default roles when a section has no "Roles:" line — everyone can see it. */
    private static final String DEFAULT_ROLES = "ADMIN,EMPLOYEE,SYSTEM_ADMIN";

    private final KnowledgeChunkRepository repository;
    private final GeminiEmbeddingService embeddingService;

    @Value("${app.knowledge.seed.enabled:true}")
    private boolean seedEnabled;

    public KnowledgeSeederService(KnowledgeChunkRepository repository,
                                  GeminiEmbeddingService embeddingService) {
        this.repository = repository;
        this.embeddingService = embeddingService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!seedEnabled) {
            log.info("Knowledge seeding disabled.");
            return;
        }

        if (repository.count() > 0) {
            log.info("Knowledge already seeded ({} chunks), skipping.",
                    repository.count());
            return;
        }

        List<Section> sections = readSections();
        if (sections.isEmpty()) {
            log.warn("Knowledge file is empty or missing: {}", KNOWLEDGE_FILE);
            return;
        }

        int seeded = 0;
        for (Section section : sections) {
            try {
                String vector = embeddingService.embedAsVectorString(section.text());
                repository.insertChunk(
                        section.text(),
                        vector,
                        KNOWLEDGE_FILE,
                        System.currentTimeMillis(),
                        section.roles()
                );
                seeded++;
            } catch (Exception e) {
                log.error("Failed to seed chunk: {}", e.getMessage());
            }
        }

        log.info("Seeded {} / {} knowledge chunks.", seeded, sections.size());
    }

    private List<Section> readSections() {
        try {
            ClassPathResource resource = new ClassPathResource(KNOWLEDGE_FILE);
            String content = new String(resource.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            return splitByHeading(content);
        } catch (IOException e) {
            log.error("Could not read knowledge file: {}", e.getMessage());
            return List.of();
        }
    }

    private List<Section> splitByHeading(String content) {
        String[] parts = content.split("(?m)^## ");
        List<Section> sections = new ArrayList<>();
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;

            String text = "## " + trimmed;
            String roles = extractRoles(trimmed);

            sections.add(new Section(text, roles));
        }
        return sections;
    }

    /**
     * Parse a "Roles: ADMIN,SYSTEM_ADMIN" line anywhere in the section.
     * Normalizes to uppercase, comma-separated, no spaces, deduplicated.
     * Always includes SYSTEM_ADMIN (platform operator sees everything).
     */
    private String extractRoles(String sectionText) {
        String[] lines = sectionText.split("\\r?\\n");
        String raw = null;
        for (String line : lines) {
            String l = line.trim();
            if (l.regionMatches(true, 0, "Roles:", 0, 6)) {
                raw = l.substring(6).trim();
                break;
            }
        }

        if (raw == null || raw.isBlank()) {
            return DEFAULT_ROLES;
        }

        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        for (String r : raw.split(",")) {
            String clean = r.trim().toUpperCase();
            if (!clean.isEmpty()) {
                set.add(clean);
            }
        }
        // SYSTEM_ADMIN always sees everything (platform operator).
        set.add("SYSTEM_ADMIN");

        return String.join(",", set);
    }

    private record Section(String text, String roles) {}
}