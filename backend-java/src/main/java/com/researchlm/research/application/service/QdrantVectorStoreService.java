package com.researchlm.research.application.service;

import com.researchlm.ai.application.TextEmbeddingService;
import com.researchlm.research.infrastructure.persistence.entity.ResearchChunkEntity;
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
import java.util.Map;
import java.util.UUID;

/** Small Qdrant REST client used by indexing and chat retrieval. */
@Service
public class QdrantVectorStoreService {

    private static final Logger log = LoggerFactory.getLogger(QdrantVectorStoreService.class);

    private final ObjectMapper objectMapper;
    private final TextEmbeddingService embeddingService;
    private final HttpClient httpClient;
    private final boolean enabled;
    private final String baseUrl;
    private final String apiKey;
    private final String collection;
    private volatile boolean collectionReady;

    public QdrantVectorStoreService(
            ObjectMapper objectMapper,
            TextEmbeddingService embeddingService,
            @Value("${app.research.qdrant.enabled:true}") boolean enabled,
            @Value("${app.research.qdrant.url:http://localhost:6333}") String baseUrl,
            @Value("${app.research.qdrant.api-key:}") String apiKey,
            @Value("${app.research.qdrant.collection:notebook_sources}") String collection) {
        this.objectMapper = objectMapper;
        this.embeddingService = embeddingService;
        this.enabled = enabled;
        this.baseUrl = trimTrailingSlash(baseUrl);
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.collection = collection == null || collection.isBlank() ? "notebook_sources" : collection.trim();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public boolean enabled() {
        return enabled && !baseUrl.isBlank();
    }

    public void replaceNotebookChunks(UUID notebookId, List<ResearchChunkEntity> chunks) {
        if (!enabled()) return;
        ensureCollection();
        deleteByNotebook(notebookId);

        List<Map<String, Object>> points = new ArrayList<>();
        for (ResearchChunkEntity chunk : chunks) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("content_chunk", chunk.getContent());
            payload.put("chunk_index", chunk.getChunkIndex());
            payload.put("notebook_id", notebookId.toString());
            if (chunk.getMetadata() != null) payload.put("metadata", chunk.getMetadata());
            if (chunk.getMetadata() != null && chunk.getMetadata().has("sourceUrl")) {
                payload.put("url", chunk.getMetadata().path("sourceUrl").asText());
            }

            Map<String, Object> point = new HashMap<>();
            point.put("id", chunk.getId().toString());
            point.put("vector", embeddingService.embed(chunk.getContent()));
            point.put("payload", payload);
            points.add(point);

            if (points.size() == 32) {
                upsert(points);
                points.clear();
            }
        }
        if (!points.isEmpty()) upsert(points);
    }

    public List<RetrievedChunk> search(UUID notebookId, String query, int limit) {
        if (!enabled() || query == null || query.isBlank()) return List.of();
        ensureCollection();

        Map<String, Object> filter = Map.of(
                "must", List.of(Map.of(
                        "key", "notebook_id",
                        "match", Map.of("value", notebookId.toString())
                ))
        );
        Map<String, Object> body = new HashMap<>();
        body.put("vector", embeddingService.embed(query));
        body.put("limit", Math.max(1, Math.min(limit, 50)));
        body.put("with_payload", true);
        body.put("filter", filter);

        JsonNode result = request("POST", "/collections/" + collection + "/points/search", body)
                .path("result");
        List<RetrievedChunk> chunks = new ArrayList<>();
        if (result.isArray()) {
            for (JsonNode hit : result) {
                JsonNode payload = hit.path("payload");
                chunks.add(new RetrievedChunk(
                        hit.path("id").asText(),
                        hit.path("score").asDouble(),
                        payload.path("content_chunk").asText(""),
                        payload.path("url").asText(null),
                        payload.path("page_title").asText(null),
                        payload.path("metadata")
                ));
            }
        }
        return chunks;
    }

    public List<RetrievedChunk> all(UUID notebookId) {
        if (!enabled()) return List.of();
        ensureCollection();
        Map<String, Object> body = Map.of(
                "filter", Map.of("must", List.of(Map.of(
                        "key", "notebook_id",
                        "match", Map.of("value", notebookId.toString())
                ))),
                "limit", 10000,
                "with_payload", true,
                "with_vectors", false
        );
        JsonNode result = request("POST", "/collections/" + collection + "/points/scroll", body)
                .path("result").path("points");
        List<RetrievedChunk> chunks = new ArrayList<>();
        if (result.isArray()) {
            for (JsonNode point : result) {
                JsonNode payload = point.path("payload");
                chunks.add(new RetrievedChunk(
                        point.path("id").asText(),
                        0.0,
                        payload.path("content_chunk").asText(""),
                        payload.path("url").asText(null),
                        payload.path("page_title").asText(null),
                        payload.path("metadata")
                ));
            }
        }
        chunks.sort(java.util.Comparator.comparingInt(chunk ->
                chunk.metadata() == null ? 0 : chunk.metadata().path("chunkIndex").asInt(0)));
        return chunks;
    }

    public void deleteByNotebook(UUID notebookId) {
        if (!enabled()) return;
        Map<String, Object> body = Map.of(
                "filter", Map.of("must", List.of(Map.of(
                        "key", "notebook_id",
                        "match", Map.of("value", notebookId.toString())
                )))
        );
        request("POST", "/collections/" + collection + "/points/delete?wait=true", body);
    }

    private synchronized void ensureCollection() {
        if (collectionReady) return;
        JsonNode response = request("GET", "/collections/" + collection, null);
        if (response.path("result").isMissingNode() || response.path("result").isNull()) {
            Map<String, Object> vectors = Map.of(
                    "size", embeddingService.dimensions(),
                    "distance", "Cosine"
            );
            request("PUT", "/collections/" + collection,
                    Map.of("vectors", vectors));
            request("PUT", "/collections/" + collection + "/index",
                    Map.of("field_name", "notebook_id", "field_schema", "keyword"));
        }
        collectionReady = true;
    }

    private void upsert(List<Map<String, Object>> points) {
        request("PUT", "/collections/" + collection + "/points?wait=true",
                Map.of("points", points));
    }

    private JsonNode request(String method, String path, Object body) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(90));
            if (!apiKey.isBlank()) builder.header("api-key", apiKey);
            HttpRequest request;
            if (body == null) {
                request = builder.method(method, HttpRequest.BodyPublishers.noBody()).build();
            } else {
                String json = objectMapper.writeValueAsString(body);
                request = builder
                        .header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(json))
                        .build();
            }
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404 && "GET".equals(method)) return objectMapper.nullNode();
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Qdrant request failed with HTTP " + response.statusCode()
                        + ": " + response.body());
            }
            return response.body() == null || response.body().isBlank()
                    ? objectMapper.nullNode()
                    : objectMapper.readTree(response.body());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Qdrant request interrupted", ex);
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException stateException) throw stateException;
            throw new IllegalStateException("Qdrant request failed", ex);
        }
    }

    private String trimTrailingSlash(String value) {
        return value == null ? "" : value.replaceAll("/+$", "");
    }

    public record RetrievedChunk(
            String id,
            double score,
            String content,
            String url,
            String title,
            JsonNode metadata
    ) {}
}
