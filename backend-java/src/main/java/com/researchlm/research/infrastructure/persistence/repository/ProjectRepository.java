package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.ProjectEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<ProjectEntity, UUID> {
    List<ProjectEntity> findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID ownerId);
    Page<ProjectEntity> findByOwnerIdAndDeletedAtIsNull(UUID ownerId, Pageable pageable);
    java.util.Optional<ProjectEntity> findByIdAndOwnerIdAndDeletedAtIsNull(UUID id, UUID ownerId);

    @Modifying
    @Transactional
    @Query(value = """
            insert into projects (id, owner_id, name, visibility, created_at, updated_at, version)
            values (:id, :ownerId, :name, 'PRIVATE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
            on conflict (id) do nothing
            """, nativeQuery = true)
    int insertSystemProject(@Param("id") UUID id,
                            @Param("ownerId") UUID ownerId,
                            @Param("name") String name);
}
