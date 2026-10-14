package com.researchlm.research.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class NotebookTagId implements Serializable {

    @Column(name = "notebook_id", nullable = false)
    private UUID notebookId;

    @Column(name = "tag_id", nullable = false)
    private UUID tagId;

    public NotebookTagId() {}

    public NotebookTagId(UUID notebookId, UUID tagId) {
        this.notebookId = notebookId;
        this.tagId = tagId;
    }

    public UUID getNotebookId() { return notebookId; }
    public void setNotebookId(UUID notebookId) { this.notebookId = notebookId; }
    public UUID getTagId() { return tagId; }
    public void setTagId(UUID tagId) { this.tagId = tagId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof NotebookTagId that)) return false;
        return Objects.equals(notebookId, that.notebookId) && Objects.equals(tagId, that.tagId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(notebookId, tagId);
    }
}
