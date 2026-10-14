package com.researchlm.agent.application;

import com.researchlm.agent.domain.ConversationMemoryStore;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class InMemoryConversationMemoryStore implements ConversationMemoryStore {

    private final Map<UUID, Map<String, JsonNode>> store = new ConcurrentHashMap<>();

    @Override
    public Map<String, JsonNode> load(UUID workflowExecutionId) {
        return new ConcurrentHashMap<>(store.getOrDefault(workflowExecutionId, new ConcurrentHashMap<>()));
    }

    @Override
    public void save(UUID workflowExecutionId, Map<String, JsonNode> memory) {
        store.put(workflowExecutionId, new ConcurrentHashMap<>(memory));
    }

    @Override
    public void clear(UUID workflowExecutionId) {
        store.remove(workflowExecutionId);
    }
}
