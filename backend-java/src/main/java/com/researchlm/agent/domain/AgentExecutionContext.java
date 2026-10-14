package com.researchlm.agent.domain;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;
import java.util.UUID;

public record AgentExecutionContext(
        UUID workflowExecutionId,
        UUID notebookId,
        String workflowType,
        JsonNode input,
        Map<String, JsonNode> memory
) {
}
