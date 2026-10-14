package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.domain.SessionStatus;
import com.researchlm.research.infrastructure.persistence.entity.ResearchSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ResearchSessionRepository extends JpaRepository<ResearchSessionEntity, UUID> {
    List<ResearchSessionEntity> findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID notebookId);
    List<ResearchSessionEntity> findByStatusAndDeletedAtIsNull(SessionStatus status);
}
