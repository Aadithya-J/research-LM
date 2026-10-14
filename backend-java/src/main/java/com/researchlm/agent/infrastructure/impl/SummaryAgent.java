package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import org.springframework.stereotype.Component;

@Component
public class SummaryAgent extends AbstractTemplateAgent {
    public SummaryAgent(AiTextService aiTextService) { super(aiTextService); }
    @Override public AgentType type() { return AgentType.SUMMARY; }
}
