package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.ResearchChunkEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ResearchChunkRepository extends JpaRepository<ResearchChunkEntity, UUID> {
    List<ResearchChunkEntity> findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(UUID notebookId);
    List<ResearchChunkEntity> findByDocumentIdAndDeletedAtIsNullOrderByChunkIndexAsc(UUID documentId);
}
