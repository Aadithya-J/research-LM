package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.MindmapEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MindmapRepository extends JpaRepository<MindmapEntity, UUID> {
    List<MindmapEntity> findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID notebookId);
}
