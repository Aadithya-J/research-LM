package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import org.springframework.stereotype.Component;

@Component
public class MindmapAgent extends AbstractTemplateAgent {
    public MindmapAgent(AiTextService aiTextService) { super(aiTextService); }
    @Override public AgentType type() { return AgentType.MINDMAP; }
}
