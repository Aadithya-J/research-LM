package com.researchlm.agent.domain;

public interface ResearchAgent {
    AgentType type();
    AgentExecutionResult execute(AgentExecutionContext context);
}
