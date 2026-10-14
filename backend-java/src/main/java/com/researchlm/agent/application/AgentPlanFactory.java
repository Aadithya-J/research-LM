package com.researchlm.agent.application;

import com.researchlm.agent.domain.AgentPlan;
import com.researchlm.agent.domain.AgentStep;
import com.researchlm.agent.domain.AgentType;
import com.researchlm.research.application.service.WorkflowTypes;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AgentPlanFactory {

    public AgentPlan forWorkflowType(String workflowType) {
        return switch (workflowType) {
            case WorkflowTypes.NOTEBOOK_RESEARCH -> new AgentPlan(List.of(
                    step(AgentType.RESEARCH_PLANNER, 2, 60_000),
                    step(AgentType.WEB_SEARCH, 2, 60_000),
                    step(AgentType.WEB_SCRAPING, 2, 120_000),
                    step(AgentType.CONTENT_CLEANING, 2, 60_000),
                    step(AgentType.EMBEDDING, 2, 60_000),
                    step(AgentType.RESEARCH_ANALYST, 2, 90_000),
                    step(AgentType.SUMMARY, 2, 90_000),
                    step(AgentType.FAQ, 2, 90_000),
                    step(AgentType.MINDMAP, 2, 90_000),
                    step(AgentType.CITATION, 2, 60_000),
                    step(AgentType.COORDINATOR, 1, 30_000)
            ));
            case WorkflowTypes.CHAT_ANSWER -> new AgentPlan(List.of(
                    step(AgentType.RETRIEVER, 2, 30_000),
                    step(AgentType.ANSWER_GENERATOR, 2, 60_000)
            ));
            case WorkflowTypes.GENERATE_AUDIO_OVERVIEW -> new AgentPlan(List.of(
                    step(AgentType.PODCAST, 2, 90_000),
                    step(AgentType.COORDINATOR, 1, 20_000)
            ));
            case WorkflowTypes.GENERATE_MINDMAP -> new AgentPlan(List.of(
                    step(AgentType.MINDMAP, 2, 90_000),
                    step(AgentType.COORDINATOR, 1, 20_000)
            ));
            default -> throw new IllegalArgumentException("Unsupported workflow type: " + workflowType);
        };
    }

    private AgentStep step(AgentType type, int retries, long timeoutMs) {
        return new AgentStep(type, retries, timeoutMs);
    }
}
