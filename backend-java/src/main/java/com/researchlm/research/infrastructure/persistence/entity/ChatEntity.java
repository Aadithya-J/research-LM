package com.researchlm.research.infrastructure.persistence.entity;

import com.researchlm.shared.persistence.AuditableSoftDeleteEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "chats")
public class ChatEntity extends AuditableSoftDeleteEntity {

    @Column(name = "notebook_id", nullable = false, unique = true)
    private UUID notebookId;

    @Column(length = 300)
    private String title;

    public UUID getNotebookId() { return notebookId; }
    public void setNotebookId(UUID notebookId) { this.notebookId = notebookId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
}
