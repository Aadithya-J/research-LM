package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

@Component
public class ContentCleaningAgent extends AbstractTemplateAgent {
    private final ObjectMapper objectMapper;

    public ContentCleaningAgent(AiTextService aiTextService, ObjectMapper objectMapper) {
        super(aiTextService);
        this.objectMapper = objectMapper;
    }

    @Override public AgentType type() { return AgentType.CONTENT_CLEANING; }

    @Override
    public AgentExecutionResult execute(AgentExecutionContext context) {
        try {
            JsonNode sources = context.input() == null ? null : context.input().path("sources");
            if (sources == null || !sources.isArray()) {
                JsonNode scraped = context.memory().get("WEB_SCRAPING");
                sources = scraped == null ? null : scraped.path("sources");
            }
            if (sources == null || !sources.isArray()) {
                JsonNode notebook = context.memory().get("NOTEBOOK_CONTEXT");
                sources = notebook == null ? objectMapper.createArrayNode() : notebook.path("sources");
            }

            ObjectNode output = objectMapper.createObjectNode();
            ArrayNode cleaned = output.putArray("sources");
            for (JsonNode source : sources) {
                ObjectNode copy = source != null && source.isObject()
                        ? (ObjectNode) source.deepCopy()
                        : objectMapper.createObjectNode();
                String content = copy.path("content").asText("")
                        .replaceAll("\\u0000", "")
                        .replaceAll("\\s+", " ")
                        .trim();
                if (!content.isBlank()) copy.put("content", content);
                cleaned.add(copy);
            }
            output.put("result", "Source content cleaned and preserved for indexing and analysis");
            return AgentExecutionResult.ok(output);
        } catch (RuntimeException ex) {
            return AgentExecutionResult.fail("Content cleaning failed: " + ex.getMessage());
        }
    }
}
