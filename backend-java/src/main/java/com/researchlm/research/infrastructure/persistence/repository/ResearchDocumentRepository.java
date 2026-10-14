package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.domain.DocumentParseStatus;
import com.researchlm.research.infrastructure.persistence.entity.ResearchDocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ResearchDocumentRepository extends JpaRepository<ResearchDocumentEntity, UUID> {
    List<ResearchDocumentEntity> findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(UUID notebookId);
    List<ResearchDocumentEntity> findByParseStatusAndDeletedAtIsNull(DocumentParseStatus parseStatus);
}
