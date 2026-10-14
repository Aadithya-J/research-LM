package com.researchlm.research.application.service;

import com.researchlm.research.infrastructure.persistence.entity.ResearchChunkEntity;
import com.researchlm.research.infrastructure.persistence.repository.ResearchChunkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Retrieves only the notebook passages relevant to a question. */
@Service
public class ResearchRetrieverService {

    private static final Logger log = LoggerFactory.getLogger(ResearchRetrieverService.class);

    private final ResearchChunkRepository chunkRepository;
    private final QdrantVectorStoreService vectorStore;
    private final int defaultTopK;

    public ResearchRetrieverService(
            ResearchChunkRepository chunkRepository,
            QdrantVectorStoreService vectorStore,
            @Value("${app.research.qdrant.top-k:8}") int defaultTopK) {
        this.chunkRepository = chunkRepository;
        this.vectorStore = vectorStore;
        this.defaultTopK = Math.max(1, Math.min(defaultTopK, 50));
    }

    public List<QdrantVectorStoreService.RetrievedChunk> search(UUID notebookId, String query, int limit) {
        int topK = Math.max(1, Math.min(limit, 50));
        if (vectorStore.enabled()) {
            try {
                List<QdrantVectorStoreService.RetrievedChunk> result = vectorStore.search(notebookId, query, topK);
                if (!result.isEmpty()) return result;
            } catch (RuntimeException ex) {
                log.warn("Qdrant retrieval failed; using PostgreSQL lexical fallback: {}", ex.getMessage());
            }
        }
        return lexicalSearch(notebookId, query, topK);
    }

    public List<QdrantVectorStoreService.RetrievedChunk> search(UUID notebookId, String query) {
        return search(notebookId, query, defaultTopK);
    }

    public List<QdrantVectorStoreService.RetrievedChunk> all(UUID notebookId) {
        if (vectorStore.enabled()) {
            try {
                List<QdrantVectorStoreService.RetrievedChunk> result = vectorStore.all(notebookId);
                if (!result.isEmpty()) return result;
            } catch (RuntimeException ex) {
                log.warn("Qdrant chunk retrieval failed; using PostgreSQL chunks: {}", ex.getMessage());
            }
        }
        return chunkRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(notebookId)
                .stream()
                .map(this::toRetrievedChunk)
                .toList();
    }

    private List<QdrantVectorStoreService.RetrievedChunk> lexicalSearch(UUID notebookId,
                                                                          String query,
                                                                          int limit) {
        Set<String> queryTokens = tokens(query);
        if (queryTokens.isEmpty()) return List.of();

        List<ScoredChunk> scored = new ArrayList<>();
        for (ResearchChunkEntity chunk : chunkRepository
                .findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(notebookId)) {
            Set<String> chunkTokens = tokens(chunk.getContent());
            long matches = queryTokens.stream().filter(chunkTokens::contains).count();
            if (matches > 0) {
                scored.add(new ScoredChunk(toRetrievedChunk(chunk), (double) matches / queryTokens.size()));
            }
        }
        return scored.stream()
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .limit(limit)
                .map(ScoredChunk::chunk)
                .toList();
    }

    private QdrantVectorStoreService.RetrievedChunk toRetrievedChunk(ResearchChunkEntity chunk) {
        String url = chunk.getMetadata() == null ? null : chunk.getMetadata().path("sourceUrl").asText(null);
        return new QdrantVectorStoreService.RetrievedChunk(
                chunk.getId().toString(),
                0.0,
                chunk.getContent(),
                url,
                null,
                chunk.getMetadata()
        );
    }

    private Set<String> tokens(String value) {
        Set<String> result = new HashSet<>();
        if (value == null) return result;
        for (String token : value.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim().split("\\s+")) {
            if (token.length() >= 3) result.add(token);
        }
        return result;
    }

    private record ScoredChunk(QdrantVectorStoreService.RetrievedChunk chunk, double score) {}
}
