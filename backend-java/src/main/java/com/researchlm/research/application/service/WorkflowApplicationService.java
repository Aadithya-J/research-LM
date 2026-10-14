package com.researchlm.research.application.service;

import com.researchlm.research.application.dto.WorkflowDtos;
import com.researchlm.research.application.mapper.ResearchMapper;
import com.researchlm.research.domain.WorkflowStatus;
import com.researchlm.research.infrastructure.persistence.entity.OutboxEventEntity;
import com.researchlm.research.infrastructure.persistence.entity.WorkflowExecutionEntity;
import com.researchlm.research.infrastructure.persistence.repository.OutboxEventRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchNotebookRepository;
import com.researchlm.research.infrastructure.persistence.repository.WorkflowExecutionRepository;
import com.researchlm.shared.exception.NotFoundException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class WorkflowApplicationService {

    private final WorkflowExecutionRepository workflowExecutionRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ResearchMapper mapper;
    private final ResearchNotebookRepository notebookRepository;
    private final ObjectMapper objectMapper;

    public WorkflowApplicationService(WorkflowExecutionRepository workflowExecutionRepository,
                                      OutboxEventRepository outboxEventRepository,
                                      ResearchMapper mapper,
                                      ObjectMapper objectMapper,
                                      ResearchNotebookRepository notebookRepository) {
        this.workflowExecutionRepository = workflowExecutionRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.notebookRepository = notebookRepository;
    }

    @Transactional
    public WorkflowDtos.WorkflowView start(WorkflowDtos.StartWorkflowCommand command, UUID initiatedBy) {
        WorkflowExecutionEntity workflow = new WorkflowExecutionEntity();
        workflow.setNotebookId(command.notebookId());
        workflow.setWorkflowType(command.workflowType());
        workflow.setStatus(WorkflowStatus.PENDING);
        workflow.setMetadata(command.metadata());
        workflow.setCreatedBy(initiatedBy);
        workflow.setUpdatedBy(initiatedBy);
        // A queued workflow has not started yet. This timestamp is populated
        // atomically when a dispatcher claims the row.
        workflow.setStartedAt(null);

        workflow = workflowExecutionRepository.save(workflow);

        publishWorkflowStarted(workflow, initiatedBy);

        return mapper.toWorkflowView(workflow);
    }

    @Transactional(readOnly = true)
    public List<WorkflowDtos.WorkflowView> listByNotebook(UUID ownerId, UUID notebookId) {
        assertOwner(ownerId, notebookId);
        return workflowExecutionRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtDesc(notebookId)
                .stream()
                .map(mapper::toWorkflowView)
                .toList();
    }

    @Transactional(readOnly = true)
    public WorkflowDtos.WorkflowView latestByNotebook(UUID ownerId, UUID notebookId) {
        assertOwner(ownerId, notebookId);
        WorkflowExecutionEntity entity = workflowExecutionRepository
                .findTopByNotebookIdAndDeletedAtIsNullOrderByCreatedAtDesc(notebookId)
                .orElseThrow(() -> new NotFoundException("No workflow found for notebook"));
        return mapper.toWorkflowView(entity);
    }

    @Transactional
    public void markRunning(UUID workflowId) {
        WorkflowExecutionEntity workflow = workflowExecutionRepository.findById(workflowId)
                .orElseThrow(() -> new NotFoundException("Workflow not found"));
        workflow.setStatus(WorkflowStatus.RUNNING);
        if (workflow.getStartedAt() == null) {
            workflow.setStartedAt(OffsetDateTime.now());
        }
        workflowExecutionRepository.save(workflow);
    }

    @Transactional
    public boolean claimPending(UUID workflowId) {
        return workflowExecutionRepository.claimPending(
                workflowId,
                OffsetDateTime.now(),
                WorkflowStatus.PENDING,
                WorkflowStatus.RUNNING
        ) == 1;
    }

    @Transactional
    public void markCompleted(UUID workflowId) {
        WorkflowExecutionEntity workflow = workflowExecutionRepository.findById(workflowId)
                .orElseThrow(() -> new NotFoundException("Workflow not found"));
        workflow.setStatus(WorkflowStatus.COMPLETED);
        workflow.setCompletedAt(OffsetDateTime.now());
        workflowExecutionRepository.save(workflow);
    }

    @Transactional
    public void markFailed(UUID workflowId, String errorMessage) {
        WorkflowExecutionEntity workflow = workflowExecutionRepository.findById(workflowId)
                .orElseThrow(() -> new NotFoundException("Workflow not found"));
        workflow.setStatus(WorkflowStatus.FAILED);
        workflow.setCompletedAt(OffsetDateTime.now());
        workflow.setErrorMessage(errorMessage);
        workflowExecutionRepository.save(workflow);
    }

    private void publishWorkflowStarted(WorkflowExecutionEntity workflow, UUID initiatedBy) {
        JsonNode payload = objectMapper.valueToTree(Map.of(
                "workflowId", workflow.getId(),
                "notebookId", workflow.getNotebookId(),
                "status", "PENDING",
                "stage", "workflow",
                "message", "Workflow queued",
                "timestamp", OffsetDateTime.now()
        ));

        OutboxEventEntity outbox = new OutboxEventEntity();
        outbox.setAggregateType("WORKFLOW_EXECUTION");
        outbox.setAggregateId(workflow.getId());
        outbox.setEventType("workflow.started");
        outbox.setPayload(payload);
        outbox.setStatus("NEW");
        outbox.setRetryCount(0);
        outboxEventRepository.save(outbox);
    }

    private void assertOwner(UUID ownerId, UUID notebookId) {
        notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(notebookId, ownerId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));
    }
}
