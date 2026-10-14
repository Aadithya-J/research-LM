package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.ResearchAgent;
import com.researchlm.ai.application.AiTextService;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;

public abstract class AbstractTemplateAgent implements ResearchAgent {

    private final AiTextService aiTextService;

    protected AbstractTemplateAgent(AiTextService aiTextService) {
        this.aiTextService = aiTextService;
    }

    @Override
    public AgentExecutionResult execute(AgentExecutionContext context) {
        try {
            String prompt = buildPrompt(context);
            Map<String, Object> payload = new HashMap<>();
            payload.put("workflowType", context.workflowType());
            payload.put("notebookId", context.notebookId());
            payload.put("memoryKeys", context.memory().keySet());
            payload.put("memory", context.memory());
            payload.put("input", context.input());
            payload.put("notebookContext", context.memory().get("NOTEBOOK_CONTEXT"));
            payload.put("agentType", type().name());

            JsonNode output = aiTextService.generateStructuredResponse(prompt, payload);
            return AgentExecutionResult.ok(output);
        } catch (Exception e) {
            return AgentExecutionResult.fail(e.getMessage());
        }
    }

    protected String buildPrompt(AgentExecutionContext context) {
        String input = context.input() == null ? "{}" : context.input().toString();
        JsonNode notebookContext = context.memory().get("NOTEBOOK_CONTEXT");
        return "Agent: " + type().name()
                + "\nNotebook context: " + (notebookContext == null ? "{}" : notebookContext)
                + "\nCurrent input: " + input;
    }

    protected AiTextService aiTextService() {
        return aiTextService;
    }
}
