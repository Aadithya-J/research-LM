package com.researchlm.research.infrastructure.persistence.entity;

import com.researchlm.shared.persistence.AuditableSoftDeleteEntity;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Entity
@Table(name = "notebook_outputs")
public class NotebookOutputEntity extends AuditableSoftDeleteEntity {

    @Column(name = "notebook_id", nullable = false, unique = true)
    private UUID notebookId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode mindmap;

    @Column(name = "audio_overview_url", columnDefinition = "TEXT")
    private String audioOverviewUrl;

    public UUID getNotebookId() { return notebookId; }
    public void setNotebookId(UUID notebookId) { this.notebookId = notebookId; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public JsonNode getMindmap() { return mindmap; }
    public void setMindmap(JsonNode mindmap) { this.mindmap = mindmap; }
    public String getAudioOverviewUrl() { return audioOverviewUrl; }
    public void setAudioOverviewUrl(String audioOverviewUrl) { this.audioOverviewUrl = audioOverviewUrl; }
}
