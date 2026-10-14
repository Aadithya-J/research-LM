package com.researchlm.research.infrastructure.persistence.entity;

import com.researchlm.research.domain.DocumentParseStatus;
import com.researchlm.research.domain.StorageProvider;
import com.researchlm.shared.persistence.AuditableSoftDeleteEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "research_documents")
public class ResearchDocumentEntity extends AuditableSoftDeleteEntity {

    @Column(name = "notebook_id", nullable = false)
    private UUID notebookId;

    @Column(name = "source_id")
    private UUID sourceId;

    @Column(name = "file_name", length = 500)
    private String fileName;

    @Column(name = "mime_type", length = 160)
    private String mimeType;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_provider", nullable = false, length = 40)
    private StorageProvider storageProvider;

    @Column(name = "storage_key", nullable = false, columnDefinition = "TEXT")
    private String storageKey;

    @Column(name = "public_url", columnDefinition = "TEXT")
    private String publicUrl;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(name = "parse_status", nullable = false, length = 40)
    private DocumentParseStatus parseStatus = DocumentParseStatus.PENDING;

    @Column(name = "parsed_markdown", columnDefinition = "TEXT")
    private String parsedMarkdown;

    public UUID getNotebookId() { return notebookId; }
    public void setNotebookId(UUID notebookId) { this.notebookId = notebookId; }
    public UUID getSourceId() { return sourceId; }
    public void setSourceId(UUID sourceId) { this.sourceId = sourceId; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getMimeType() { return mimeType; }
    public void setMimeType(String mimeType) { this.mimeType = mimeType; }
    public StorageProvider getStorageProvider() { return storageProvider; }
    public void setStorageProvider(StorageProvider storageProvider) { this.storageProvider = storageProvider; }
    public String getStorageKey() { return storageKey; }
    public void setStorageKey(String storageKey) { this.storageKey = storageKey; }
    public String getPublicUrl() { return publicUrl; }
    public void setPublicUrl(String publicUrl) { this.publicUrl = publicUrl; }
    public Long getFileSizeBytes() { return fileSizeBytes; }
    public void setFileSizeBytes(Long fileSizeBytes) { this.fileSizeBytes = fileSizeBytes; }
    public DocumentParseStatus getParseStatus() { return parseStatus; }
    public void setParseStatus(DocumentParseStatus parseStatus) { this.parseStatus = parseStatus; }
    public String getParsedMarkdown() { return parsedMarkdown; }
    public void setParsedMarkdown(String parsedMarkdown) { this.parsedMarkdown = parsedMarkdown; }
}
