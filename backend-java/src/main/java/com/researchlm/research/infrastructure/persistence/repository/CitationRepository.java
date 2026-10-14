package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.CitationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CitationRepository extends JpaRepository<CitationEntity, UUID> {
    List<CitationEntity> findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(UUID notebookId);
    List<CitationEntity> findByMessageIdAndDeletedAtIsNull(UUID messageId);
}
