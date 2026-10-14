package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.MessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<MessageEntity, UUID> {
    List<MessageEntity> findByChatIdAndDeletedAtIsNullOrderBySequenceNoAsc(UUID chatId);
    long countByChatIdAndDeletedAtIsNull(UUID chatId);
}
