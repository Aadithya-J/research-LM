package com.researchlm.ai.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Produces fixed-size vectors for research chunks.
 *
 * OpenAI-compatible embeddings are used when configured. A deterministic local
 * hashing embedding keeps the local stack usable without another API key and
 * gives Qdrant a real vector index instead of silently reverting to full-text
 * context.
 */
@Service
public class TextEmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(TextEmbeddingService.class);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final int dimensions;

    public TextEmbeddingService(
            ObjectMapper objectMapper,
            @Value("${app.research.embeddings.api-key:}") String apiKey,
            @Value("${app.research.embeddings.base-url:https://api.openai.com/v1}") String baseUrl,
            @Value("${app.research.embeddings.model:text-embedding-3-small}") String model,
            @Value("${app.research.embeddings.dimensions:1536}") int dimensions) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.baseUrl = trimTrailingSlash(baseUrl);
        this.model = model == null || model.isBlank() ? "text-embedding-3-small" : model.trim();
        this.dimensions = Math.max(64, dimensions);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public int dimensions() {
        return dimensions;
    }

    public List<Float> embed(String text) {
        String normalized = text == null ? "" : text.trim();
        if (normalized.isBlank()) {
            return zeros();
        }
        if (!apiKey.isBlank()) {
            try {
                return embedWithOpenAi(normalized);
            } catch (RuntimeException ex) {
                log.warn("Embedding provider failed; using local embedding fallback: {}", ex.getMessage());
            }
        }
        return localEmbedding(normalized);
    }

    private List<Float> embedWithOpenAi(String text) {
        Map<String, Object> body = new HashMap<>();
        body.put("input", text);
        body.put("model", model);
        body.put("dimensions", dimensions);

        try {
            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/embeddings"))
                    .timeout(Duration.ofSeconds(60))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Embedding request failed with HTTP " + response.statusCode());
            }
            JsonNode vector = objectMapper.readTree(response.body()).at("/data/0/embedding");
            if (!vector.isArray() || vector.size() != dimensions) {
                throw new IllegalStateException("Embedding provider returned an unexpected vector size");
            }
            List<Float> result = new ArrayList<>(dimensions);
            vector.forEach(value -> result.add((float) value.asDouble()));
            return normalize(result);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Embedding request interrupted", ex);
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException stateException) {
                throw stateException;
            }
            throw new IllegalStateException("Embedding request failed", ex);
        }
    }

    private List<Float> localEmbedding(String text) {
        float[] vector = new float[dimensions];
        String[] tokens = text.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim()
                .split("\\s+");

        for (String token : tokens) {
            if (token.length() < 2) continue;
            int first = Math.floorMod(token.hashCode(), dimensions);
            int second = Math.floorMod((token + "#").hashCode(), dimensions);
            vector[first] += 1.0f;
            vector[second] += 0.5f;
        }

        List<Float> result = new ArrayList<>(dimensions);
        for (float value : vector) result.add(value);
        return normalize(result);
    }

    private List<Float> normalize(List<Float> values) {
        double norm = Math.sqrt(values.stream().mapToDouble(value -> value * value).sum());
        if (norm == 0.0) return values;
        List<Float> normalized = new ArrayList<>(values.size());
        for (float value : values) normalized.add((float) (value / norm));
        return normalized;
    }

    private List<Float> zeros() {
        List<Float> result = new ArrayList<>(dimensions);
        for (int i = 0; i < dimensions; i++) result.add(0.0f);
        return result;
    }

    private String trimTrailingSlash(String value) {
        return value == null ? "" : value.replaceAll("/+$", "");
    }
}
