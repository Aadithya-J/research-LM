package com.researchlm.agent.domain;

public record AgentStep(
        AgentType agentType,
        int maxRetries,
        long timeoutMs
) {
}
