package com.researchlm.agent.domain;

import com.fasterxml.jackson.databind.JsonNode;

public record AgentExecutionResult(
        boolean success,
        JsonNode output,
        String errorMessage
) {
    public static AgentExecutionResult ok(JsonNode output) {
        return new AgentExecutionResult(true, output, null);
    }

    public static AgentExecutionResult fail(String error) {
        return new AgentExecutionResult(false, null, error);
    }
}
