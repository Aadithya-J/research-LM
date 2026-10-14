package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

@Component
public class ResearchPlannerAgent extends AbstractTemplateAgent {
    private final ObjectMapper objectMapper;

    public ResearchPlannerAgent(AiTextService aiTextService, ObjectMapper objectMapper) {
        super(aiTextService);
        this.objectMapper = objectMapper;
    }

    @Override public AgentType type() { return AgentType.RESEARCH_PLANNER; }

    @Override
    public AgentExecutionResult execute(AgentExecutionContext context) {
        var notebookContext = context.memory().get("NOTEBOOK_CONTEXT");
        String topic = notebookContext != null
                ? notebookContext.path("topic").asText("")
                : context.input() == null ? "" : context.input().path("topic").asText("");
        ObjectNode output = objectMapper.createObjectNode();
        ArrayNode queries = output.putArray("search_queries");
        if (topic.isBlank()) {
            output.put("result", "No topic was supplied; using the notebook's existing sources");
            return AgentExecutionResult.ok(output);
        }
        queries.add(topic.trim());
        queries.add(topic.trim() + " latest research");
        queries.add(topic.trim() + " primary sources");
        output.put("result", "Search queries generated from the notebook topic");
        return AgentExecutionResult.ok(output);
    }
}
