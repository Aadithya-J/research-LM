package com.researchlm.agent.domain;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;
import java.util.UUID;

public interface ConversationMemoryStore {
    Map<String, JsonNode> load(UUID workflowExecutionId);
    void save(UUID workflowExecutionId, Map<String, JsonNode> memory);
    void clear(UUID workflowExecutionId);
}
