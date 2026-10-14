package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.ChatEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ChatRepository extends JpaRepository<ChatEntity, UUID> {
    Optional<ChatEntity> findByNotebookIdAndDeletedAtIsNull(UUID notebookId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select chat from ChatEntity chat where chat.notebookId = :notebookId and chat.deletedAt is null")
    Optional<ChatEntity> findByNotebookIdAndDeletedAtIsNullForUpdate(@Param("notebookId") UUID notebookId);
}
