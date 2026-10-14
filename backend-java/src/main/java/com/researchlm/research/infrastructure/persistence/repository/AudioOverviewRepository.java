package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.AudioOverviewEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AudioOverviewRepository extends JpaRepository<AudioOverviewEntity, UUID> {
    List<AudioOverviewEntity> findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID notebookId);
}
