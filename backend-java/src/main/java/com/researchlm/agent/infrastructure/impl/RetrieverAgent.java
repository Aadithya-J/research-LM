package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import com.researchlm.research.application.service.QdrantVectorStoreService;
import com.researchlm.research.application.service.ResearchRetrieverService;
import com.researchlm.research.infrastructure.persistence.repository.ResearchSourceRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

@Component
public class RetrieverAgent extends AbstractTemplateAgent {
    private final ResearchRetrieverService retrieverService;
    private final ResearchSourceRepository sourceRepository;
    private final ObjectMapper objectMapper;

    public RetrieverAgent(
            AiTextService aiTextService,
            ResearchRetrieverService retrieverService,
            ResearchSourceRepository sourceRepository,
            ObjectMapper objectMapper) {
        super(aiTextService);
        this.retrieverService = retrieverService;
        this.sourceRepository = sourceRepository;
        this.objectMapper = objectMapper;
    }

    @Override public AgentType type() { return AgentType.RETRIEVER; }

    @Override
    public AgentExecutionResult execute(AgentExecutionContext context) {
        try {
            String question = context.input() == null ? "" : context.input().path("question")
                    .asText(context.input().path("content").asText(""));
            if (question.isBlank()) return AgentExecutionResult.fail("Chat question is missing");

            ObjectNode output = objectMapper.createObjectNode();
            output.put("question", question);
            ArrayNode sources = output.putArray("sources");
            for (QdrantVectorStoreService.RetrievedChunk chunk : retrieverService.search(context.notebookId(), question)) {
                ObjectNode source = sources.addObject();
                source.put("content", chunk.content());
                source.put("score", chunk.score());
                if (chunk.url() != null) source.put("url", chunk.url());
                if (chunk.title() != null) source.put("title", chunk.title());
            }

            if (sources.isEmpty()) {
                sourceRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(context.notebookId())
                        .forEach(source -> {
                            if (source.getSourceContent() == null || source.getSourceContent().isBlank()) return;
                            ObjectNode item = sources.addObject();
                            item.put("content", source.getSourceContent());
                            if (source.getSourceUrl() != null) item.put("url", source.getSourceUrl());
                            if (source.getSourceLabel() != null) item.put("title", source.getSourceLabel());
                        });
            }
            output.put("result", sources.isEmpty()
                    ? "No indexed source passages matched the question"
                    : "Relevant notebook passages retrieved");
            return AgentExecutionResult.ok(output);
        } catch (RuntimeException ex) {
            return AgentExecutionResult.fail("Retrieval failed: " + ex.getMessage());
        }
    }
}
