package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.domain.SourceType;
import com.researchlm.research.infrastructure.persistence.entity.ResearchSourceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ResearchSourceRepository extends JpaRepository<ResearchSourceEntity, UUID> {
    List<ResearchSourceEntity> findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(UUID notebookId);
    List<ResearchSourceEntity> findByNotebookIdAndSourceTypeAndDeletedAtIsNull(UUID notebookId, SourceType sourceType);
}
