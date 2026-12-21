package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.entity.KnowledgeChunk;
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

        List<String> chunks = readChunks();
        if (chunks.isEmpty()) {
            log.warn("Knowledge file is empty or missing: {}", KNOWLEDGE_FILE);
            return;
        }

        int seeded = 0;
        for (String chunk : chunks) {
            try {
                String vector = embeddingService.embedAsVectorString(chunk);
                repository.insertChunk(
                        chunk,
                        vector,
                        KNOWLEDGE_FILE,
                        System.currentTimeMillis()
                );
                seeded++;
            } catch (Exception e) {
                log.error("Failed to seed chunk: {}", e.getMessage());
            }
        }

        log.info("Seeded {} / {} knowledge chunks.", seeded, chunks.size());
    }

    private List<String> readChunks() {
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

    private List<String> splitByHeading(String content) {
        String[] parts = content.split("(?m)^## ");
        List<String> chunks = new ArrayList<>();
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                chunks.add("## " + trimmed);
            }
        }
        return chunks;
    }
}