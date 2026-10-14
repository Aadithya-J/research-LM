package com.researchlm.auth.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {
    Optional<UserEntity> findByEmailAndDeletedAtIsNull(String email);
    boolean existsByEmailAndDeletedAtIsNull(String email);
    Optional<UserEntity> findByIdAndDeletedAtIsNull(UUID id);

    @Modifying
    @Transactional
    @Query(value = """
            insert into users (id, email, display_name, role, is_active, created_at, updated_at, version)
            values (:id, :email, :displayName, 'ADMIN', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
            on conflict (id) do nothing
            """, nativeQuery = true)
    int insertSystemUser(@Param("id") UUID id,
                         @Param("email") String email,
                         @Param("displayName") String displayName);
}
