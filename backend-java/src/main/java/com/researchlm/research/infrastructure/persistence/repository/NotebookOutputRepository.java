package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.NotebookOutputEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NotebookOutputRepository extends JpaRepository<NotebookOutputEntity, UUID> {
    Optional<NotebookOutputEntity> findByNotebookIdAndDeletedAtIsNull(UUID notebookId);
}
