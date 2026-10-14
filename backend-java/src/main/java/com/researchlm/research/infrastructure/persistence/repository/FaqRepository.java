package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.FaqEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FaqRepository extends JpaRepository<FaqEntity, UUID> {
    List<FaqEntity> findByNotebookIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(UUID notebookId);
}
