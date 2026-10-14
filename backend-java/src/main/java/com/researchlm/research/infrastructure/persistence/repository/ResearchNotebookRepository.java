package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.domain.NotebookStatus;
import com.researchlm.research.infrastructure.persistence.entity.ResearchNotebookEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ResearchNotebookRepository extends JpaRepository<ResearchNotebookEntity, UUID> {
    List<ResearchNotebookEntity> findByProjectIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID projectId);
    List<ResearchNotebookEntity> findByProjectIdAndOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID projectId, UUID ownerId);
    List<ResearchNotebookEntity> findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID ownerId);
    List<ResearchNotebookEntity> findByProjectIdAndDeletedAtIsNull(UUID projectId);
    Optional<ResearchNotebookEntity> findByIdAndDeletedAtIsNull(UUID id);
    Optional<ResearchNotebookEntity> findByIdAndOwnerIdAndDeletedAtIsNull(UUID id, UUID ownerId);
    List<ResearchNotebookEntity> findByStatusAndDeletedAtIsNull(NotebookStatus status);
    List<ResearchNotebookEntity> findTop100ByDeletedAtIsNullOrderByUpdatedAtDesc();

    @Query("""
            select n from ResearchNotebookEntity n
            where n.ownerId = :ownerId
              and n.deletedAt is null
              and (:projectId is null or n.projectId = :projectId)
              and (:cursorUpdatedAt is null
                   or n.updatedAt < :cursorUpdatedAt
                   or (n.updatedAt = :cursorUpdatedAt and n.id < :cursorId))
            order by n.updatedAt desc, n.id desc
            """)
    List<ResearchNotebookEntity> findSliceByOwnerProjectAndCursor(
            @Param("ownerId") UUID ownerId,
            @Param("projectId") UUID projectId,
            @Param("cursorUpdatedAt") OffsetDateTime cursorUpdatedAt,
            @Param("cursorId") UUID cursorId,
            Pageable pageable
    );
}
