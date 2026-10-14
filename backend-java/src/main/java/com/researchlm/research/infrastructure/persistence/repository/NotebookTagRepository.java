package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.NotebookTagEntity;
import com.researchlm.research.infrastructure.persistence.entity.NotebookTagId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotebookTagRepository extends JpaRepository<NotebookTagEntity, NotebookTagId> {
    List<NotebookTagEntity> findByIdNotebookId(UUID notebookId);
    List<NotebookTagEntity> findByIdTagId(UUID tagId);
}
