package com.researchlm.research.application.dto;

import com.researchlm.research.domain.WorkflowStatus;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.UUID;

public final class WorkflowDtos {

    private WorkflowDtos() {}

    public record StartWorkflowCommand(
            UUID notebookId,
            String workflowType,
            JsonNode metadata
    ) {}

    public record WorkflowView(
            UUID id,
            UUID notebookId,
            String workflowType,
            WorkflowStatus status,
            OffsetDateTime startedAt,
            OffsetDateTime completedAt,
            String errorMessage,
            JsonNode metadata,
            OffsetDateTime createdAt
    ) {}
}
