package com.researchlm.agent.application;

import com.researchlm.agent.domain.AgentType;
import com.researchlm.agent.domain.ResearchAgent;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class AgentRegistry {

    private final Map<AgentType, ResearchAgent> agents = new EnumMap<>(AgentType.class);

    public AgentRegistry(List<ResearchAgent> discoveredAgents) {
        for (ResearchAgent agent : discoveredAgents) {
            agents.put(agent.type(), agent);
        }
    }

    public ResearchAgent get(AgentType type) {
        ResearchAgent agent = agents.get(type);
        if (agent == null) {
            throw new IllegalArgumentException("No agent registered for " + type);
        }
        return agent;
    }
}
