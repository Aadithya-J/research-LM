package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.ApiKeyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ApiKeyRepository extends JpaRepository<ApiKeyEntity, UUID> {
    List<ApiKeyEntity> findByUserIdAndDeletedAtIsNull(UUID userId);
    List<ApiKeyEntity> findByUserIdAndProviderAndDeletedAtIsNull(UUID userId, String provider);
}
