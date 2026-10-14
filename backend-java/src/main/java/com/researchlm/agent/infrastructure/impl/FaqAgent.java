package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import org.springframework.stereotype.Component;

@Component
public class FaqAgent extends AbstractTemplateAgent {
    public FaqAgent(AiTextService aiTextService) { super(aiTextService); }
    @Override public AgentType type() { return AgentType.FAQ; }
}
