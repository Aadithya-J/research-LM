package com.researchlm.research.infrastructure.persistence.entity;

import com.researchlm.research.domain.AgentExecutionStatus;
import com.researchlm.shared.persistence.AuditableSoftDeleteEntity;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "agent_executions")
public class AgentExecutionEntity extends AuditableSoftDeleteEntity {

    @Column(name = "workflow_execution_id", nullable = false)
    private UUID workflowExecutionId;

    @Column(name = "agent_name", nullable = false, length = 120)
    private String agentName;

    @Column(length = 80)
    private String stage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AgentExecutionStatus status;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "timeout_ms")
    private Long timeoutMs;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "input_payload", columnDefinition = "jsonb")
    private JsonNode inputPayload;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "output_payload", columnDefinition = "jsonb")
    private JsonNode outputPayload;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    public UUID getWorkflowExecutionId() { return workflowExecutionId; }
    public void setWorkflowExecutionId(UUID workflowExecutionId) { this.workflowExecutionId = workflowExecutionId; }
    public String getAgentName() { return agentName; }
    public void setAgentName(String agentName) { this.agentName = agentName; }
    public String getStage() { return stage; }
    public void setStage(String stage) { this.stage = stage; }
    public AgentExecutionStatus getStatus() { return status; }
    public void setStatus(AgentExecutionStatus status) { this.status = status; }
    public OffsetDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(OffsetDateTime startedAt) { this.startedAt = startedAt; }
    public OffsetDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(OffsetDateTime completedAt) { this.completedAt = completedAt; }
    public int getRetryCount() { return retryCount; }
    public void setRetryCount(int retryCount) { this.retryCount = retryCount; }
    public Long getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(Long timeoutMs) { this.timeoutMs = timeoutMs; }
    public JsonNode getInputPayload() { return inputPayload; }
    public void setInputPayload(JsonNode inputPayload) { this.inputPayload = inputPayload; }
    public JsonNode getOutputPayload() { return outputPayload; }
    public void setOutputPayload(JsonNode outputPayload) { this.outputPayload = outputPayload; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
}
