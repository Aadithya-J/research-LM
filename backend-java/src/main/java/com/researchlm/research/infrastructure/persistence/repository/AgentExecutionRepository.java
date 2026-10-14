package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.domain.AgentExecutionStatus;
import com.researchlm.research.infrastructure.persistence.entity.AgentExecutionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AgentExecutionRepository extends JpaRepository<AgentExecutionEntity, UUID> {
    List<AgentExecutionEntity> findByWorkflowExecutionIdAndDeletedAtIsNullOrderByCreatedAtAsc(UUID workflowExecutionId);
    List<AgentExecutionEntity> findByStatusAndDeletedAtIsNull(AgentExecutionStatus status);
}
