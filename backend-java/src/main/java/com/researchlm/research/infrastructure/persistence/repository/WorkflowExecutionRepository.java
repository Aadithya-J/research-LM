package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.domain.WorkflowStatus;
import com.researchlm.research.infrastructure.persistence.entity.WorkflowExecutionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface WorkflowExecutionRepository extends JpaRepository<WorkflowExecutionEntity, UUID> {
    List<WorkflowExecutionEntity> findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID notebookId);
    java.util.Optional<WorkflowExecutionEntity> findTopByNotebookIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID notebookId);
    List<WorkflowExecutionEntity> findByStatusAndDeletedAtIsNull(WorkflowStatus status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("""
            update WorkflowExecutionEntity w
               set w.status = :runningStatus,
                   w.startedAt = :startedAt
             where w.id = :workflowId
               and w.status = :pendingStatus
               and w.deletedAt is null
            """)
    int claimPending(@Param("workflowId") UUID workflowId,
                     @Param("startedAt") OffsetDateTime startedAt,
                     @Param("pendingStatus") WorkflowStatus pendingStatus,
                     @Param("runningStatus") WorkflowStatus runningStatus);
}
