package com.hrstack.hr_stack.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class GeminiEmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(GeminiEmbeddingService.class);

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.embedding.model:text-embedding-004}")
    private String embeddingModel;

    public GeminiEmbeddingService(RestClient.Builder builder, ObjectMapper objectMapper) {
        this.restClient = builder.baseUrl(BASE_URL).build();
        this.objectMapper = objectMapper;
    }

    /**
     * Returns the embedding as a pgvector-compatible string: "[0.12,-0.8,...]"
     */
    public String embedAsVectorString(String text) {
        List<Double> values = embed(text);
        return toVectorString(values);
    }

    public List<Double> embed(String text) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("GEMINI_API_KEY is not configured");
        }

        String url = "/models/" + embeddingModel + ":embedContent?key=" + apiKey;

        Map<String, Object> body = Map.of(
                "model", "models/" + embeddingModel,
                "content", Map.of(
                        "parts", List.of(Map.of("text", text))
                ),
                "outputDimensionality", 768
        );

        try {
            String raw = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(raw);
            JsonNode valuesNode = root.path("embedding").path("values");

            if (!valuesNode.isArray() || valuesNode.isEmpty()) {
                throw new IllegalStateException("Gemini embedding response has no values");
            }

            List<Double> result = new ArrayList<>(valuesNode.size());
            for (JsonNode v : valuesNode) {
                result.add(v.asDouble());
            }
            return result;

        } catch (Exception e) {
            log.error("Gemini embedding call failed: {}", e.getMessage());
            throw new RuntimeException("Gemini embedding failed", e);
        }
    }

    private String toVectorString(List<Double> values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(values.get(i));
        }
        sb.append(']');
        return sb.toString();
    }
}