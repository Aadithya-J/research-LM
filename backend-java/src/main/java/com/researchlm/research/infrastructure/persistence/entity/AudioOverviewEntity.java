package com.researchlm.research.infrastructure.persistence.entity;

import com.fasterxml.jackson.databind.JsonNode;
import com.researchlm.shared.persistence.AuditableSoftDeleteEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Entity
@Table(name = "audio_overviews")
public class AudioOverviewEntity extends AuditableSoftDeleteEntity {

    @Column(name = "notebook_id", nullable = false)
    private UUID notebookId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode transcript;

    @Column(name = "storage_provider", length = 40)
    private String storageProvider;

    @Column(name = "audio_url", columnDefinition = "TEXT")
    private String audioUrl;

    @Column(nullable = false, length = 40)
    private String status;

    public UUID getNotebookId() { return notebookId; }
    public void setNotebookId(UUID notebookId) { this.notebookId = notebookId; }
    public JsonNode getTranscript() { return transcript; }
    public void setTranscript(JsonNode transcript) { this.transcript = transcript; }
    public String getStorageProvider() { return storageProvider; }
    public void setStorageProvider(String storageProvider) { this.storageProvider = storageProvider; }
    public String getAudioUrl() { return audioUrl; }
    public void setAudioUrl(String audioUrl) { this.audioUrl = audioUrl; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
