package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.EmbeddingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmbeddingRepository extends JpaRepository<EmbeddingEntity, UUID> {
    Optional<EmbeddingEntity> findByVectorId(String vectorId);
    List<EmbeddingEntity> findByNotebookIdAndDeletedAtIsNull(UUID notebookId);
    void deleteByNotebookId(UUID notebookId);
}
