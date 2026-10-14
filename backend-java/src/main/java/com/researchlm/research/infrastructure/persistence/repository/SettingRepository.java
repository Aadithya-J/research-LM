package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.SettingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SettingRepository extends JpaRepository<SettingEntity, UUID> {
    List<SettingEntity> findByUserIdAndDeletedAtIsNull(UUID userId);
    Optional<SettingEntity> findByUserIdAndKeyAndDeletedAtIsNull(UUID userId, String key);
}
