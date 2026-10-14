package com.researchlm.research.infrastructure.persistence.entity;

import com.researchlm.research.domain.NotebookStatus;
import com.researchlm.shared.persistence.AuditableSoftDeleteEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "research_notebooks")
public class ResearchNotebookEntity extends AuditableSoftDeleteEntity {

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(length = 300)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String topic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotebookStatus status = NotebookStatus.IN_QUEUE;

    @Column(name = "status_message", columnDefinition = "TEXT")
    private String statusMessage;

    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }
    public NotebookStatus getStatus() { return status; }
    public void setStatus(NotebookStatus status) { this.status = status; }
    public String getStatusMessage() { return statusMessage; }
    public void setStatusMessage(String statusMessage) { this.statusMessage = statusMessage; }
}
