package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import com.researchlm.research.application.service.QdrantVectorStoreService;
import com.researchlm.research.application.service.ResearchRetrieverService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class PodcastAgent extends AbstractTemplateAgent {
    private final ResearchRetrieverService retrieverService;
    private final ObjectMapper objectMapper;

    public PodcastAgent(
            AiTextService aiTextService,
            ResearchRetrieverService retrieverService,
            ObjectMapper objectMapper) {
        super(aiTextService);
        this.retrieverService = retrieverService;
        this.objectMapper = objectMapper;
    }

    @Override public AgentType type() { return AgentType.PODCAST; }

    @Override
    public AgentExecutionResult execute(AgentExecutionContext context) {
        try {
            String research = retrieverService.all(context.notebookId()).stream()
                    .map(QdrantVectorStoreService.RetrievedChunk::content)
                    .filter(value -> value != null && !value.isBlank())
                    .reduce((left, right) -> left + "\n\n" + right)
                    .orElseGet(() -> sourceText(context));
            if (research.isBlank()) return AgentExecutionResult.fail("No indexed research content is available for audio");
            research = research.length() > 80_000 ? research.substring(0, 80_000) + "\n[truncated]" : research;

            if (aiTextService().hasConfiguredProvider()) {
                Map<String, Object> payload = new HashMap<>();
                ObjectNode input = objectMapper.createObjectNode();
                input.put("research", research);
                payload.put("agentType", type().name());
                payload.put("input", input);
                payload.put("notebookContext", context.memory().get("NOTEBOOK_CONTEXT"));
                JsonNode generated = aiTextService().generateStructuredResponse(
                        "Write a concise 4-5 minute podcast transcript about the research. "
                                + "Return JSON with transcript as an array of {name, transcript} objects. "
                                + "Use Michael as host and Sarah as expert. Do not invent unsupported facts.",
                        payload);
                if (hasTranscript(generated)) return AgentExecutionResult.ok(generated);
            }

            ObjectNode fallback = objectMapper.createObjectNode();
            ArrayNode transcript = fallback.putArray("transcript");
            ObjectNode intro = transcript.addObject();
            intro.put("name", "Michael");
            intro.put("transcript", "Welcome to the ResearchLM audio overview. Today we are reviewing the key findings from this notebook.");
            ObjectNode findings = transcript.addObject();
            findings.put("name", "Sarah");
            findings.put("transcript", research.length() > 12_000 ? research.substring(0, 12_000) : research);
            return AgentExecutionResult.ok(fallback);
        } catch (Exception ex) {
            return AgentExecutionResult.fail("Podcast transcript generation failed: " + ex.getMessage());
        }
    }

    private boolean hasTranscript(JsonNode node) {
        JsonNode transcript = node == null ? null : node.get("transcript");
        return transcript != null && ((transcript.isTextual() && !transcript.asText().isBlank())
                || (transcript.isArray() && transcript.size() > 0));
    }

    private String sourceText(AgentExecutionContext context) {
        JsonNode notebook = context.memory().get("NOTEBOOK_CONTEXT");
        if (notebook == null || !notebook.path("sources").isArray()) return "";
        StringBuilder result = new StringBuilder();
        notebook.path("sources").forEach(source -> {
            String content = source.path("content").asText("").trim();
            if (!content.isBlank()) result.append(content).append("\n\n");
        });
        return result.toString().trim();
    }
}
