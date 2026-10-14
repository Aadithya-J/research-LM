package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import com.researchlm.research.application.service.QdrantVectorStoreService;
import com.researchlm.research.infrastructure.persistence.entity.ResearchChunkEntity;
import com.researchlm.research.infrastructure.persistence.repository.ResearchChunkRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Persists bounded notebook-scoped chunks used by the Java chat retriever. */
@Component
public class EmbeddingAgent extends AbstractTemplateAgent {

    private static final int CHUNK_SIZE = 4_000;

    private final ResearchChunkRepository chunkRepository;
    private final ObjectMapper objectMapper;
    private final QdrantVectorStoreService vectorStore;

    public EmbeddingAgent(AiTextService aiTextService,
                          ResearchChunkRepository chunkRepository,
                          ObjectMapper objectMapper,
                          QdrantVectorStoreService vectorStore) {
        super(aiTextService);
        this.chunkRepository = chunkRepository;
        this.objectMapper = objectMapper;
        this.vectorStore = vectorStore;
    }

    @Override
    public AgentType type() { return AgentType.EMBEDDING; }

    @Override
    public AgentExecutionResult execute(AgentExecutionContext context) {
        try {
            JsonNode sources = sourceArray(context);
            List<ResearchChunkEntity> chunks = new ArrayList<>();
            int chunkIndex = 0;
            if (sources.isArray()) {
                for (JsonNode source : sources) {
                    String content = source.path("content").asText("").trim();
                    if (content.isBlank()) continue;
                    String sourceType = source.path("type").asText("UNKNOWN");
                    String sourceUrl = source.path("url").asText("");
                    for (int start = 0; start < content.length(); start += CHUNK_SIZE) {
                        String piece = content.substring(start, Math.min(content.length(), start + CHUNK_SIZE));
                        ResearchChunkEntity chunk = new ResearchChunkEntity();
                        chunk.setNotebookId(context.notebookId());
                        chunk.setChunkIndex(chunkIndex);
                        chunk.setTokenCount(Math.max(1, piece.length() / 4));
                        chunk.setContent(piece);
                        ObjectNode metadata = objectMapper.createObjectNode();
                        metadata.put("chunkIndex", chunkIndex++);
                        metadata.put("sourceType", sourceType);
                        if (!sourceUrl.isBlank()) metadata.put("sourceUrl", sourceUrl);
                        chunk.setMetadata(metadata);
                        chunks.add(chunk);
                    }
                }
            }

            var existing = chunkRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(context.notebookId());
            OffsetDateTime now = OffsetDateTime.now();
            existing.forEach(chunk -> chunk.setDeletedAt(now));
            chunkRepository.saveAll(existing);
            if (!chunks.isEmpty()) {
                chunkRepository.saveAll(chunks);
                vectorStore.replaceNotebookChunks(context.notebookId(), chunks);
            } else if (vectorStore.enabled()) {
                vectorStore.deleteByNotebook(context.notebookId());
            }

            return AgentExecutionResult.ok(objectMapper.valueToTree(Map.of(
                    "chunkCount", chunks.size(),
                    "vectorCount", vectorStore.enabled() ? chunks.size() : 0,
                    "result", "Notebook content was chunked and indexed for notebook-scoped retrieval"
            )));
        } catch (RuntimeException ex) {
            return AgentExecutionResult.fail("Embedding/indexing failed: " + ex.getMessage());
        }
    }

    private JsonNode sourceArray(AgentExecutionContext context) {
        JsonNode current = context.input();
        if (current != null && current.path("sources").isArray()) {
            return current.path("sources");
        }
        JsonNode scraped = context.memory().get("WEB_SCRAPING");
        if (scraped != null && scraped.path("sources").isArray()) {
            return scraped.path("sources");
        }
        JsonNode notebook = context.memory().get("NOTEBOOK_CONTEXT");
        return notebook == null ? objectMapper.createArrayNode() : notebook.path("sources");
    }
}
