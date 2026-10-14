package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class ResearchAnalystAgent extends AbstractTemplateAgent {
    private final ObjectMapper objectMapper;

    public ResearchAnalystAgent(AiTextService aiTextService, ObjectMapper objectMapper) {
        super(aiTextService);
        this.objectMapper = objectMapper;
    }

    @Override public AgentType type() { return AgentType.RESEARCH_ANALYST; }

    @Override
    public AgentExecutionResult execute(AgentExecutionContext context) {
        try {
            JsonNode sources = sourceArray(context);
            StringBuilder research = new StringBuilder();
            if (sources != null && sources.isArray()) {
                for (JsonNode source : sources) {
                    String content = source.path("content").asText("").trim();
                    if (!content.isBlank()) {
                        research.append("Source ")
                                .append(source.path("url").asText(source.path("label").asText("manual")))
                                .append(":\n")
                                .append(content)
                                .append("\n\n");
                    }
                }
            }
            ObjectNode input = objectMapper.createObjectNode();
            input.put("research", research.toString());
            input.set("sources", sources == null ? objectMapper.createArrayNode() : sources);

            Map<String, Object> payload = new HashMap<>();
            payload.put("agentType", type().name());
            payload.put("input", input);
            payload.put("notebookContext", context.memory().get("NOTEBOOK_CONTEXT"));
            payload.put("memory", context.memory());
            JsonNode output = aiTextService().generateStructuredResponse(
                    "Analyze the supplied research content. Return JSON with a result field containing evidence-based findings. "
                            + "Do not invent facts or citations.",
                    payload);
            return AgentExecutionResult.ok(output);
        } catch (Exception ex) {
            return AgentExecutionResult.fail("Research analysis failed: " + ex.getMessage());
        }
    }

    private JsonNode sourceArray(AgentExecutionContext context) {
        JsonNode input = context.input();
        if (input != null && input.path("sources").isArray()) return input.path("sources");
        JsonNode cleaned = context.memory().get("CONTENT_CLEANING");
        if (cleaned != null && cleaned.path("sources").isArray()) return cleaned.path("sources");
        JsonNode scraped = context.memory().get("WEB_SCRAPING");
        if (scraped != null && scraped.path("sources").isArray()) return scraped.path("sources");
        JsonNode notebook = context.memory().get("NOTEBOOK_CONTEXT");
        return notebook == null ? objectMapper.createArrayNode() : notebook.path("sources");
    }
}
