package com.researchlm.auth.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, UUID> {
    Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);
    void deleteByUserIdAndRevokedAtIsNotNullAndExpiresAtBefore(UUID userId, OffsetDateTime expiresAt);

    @Modifying
    @Transactional
    @Query("""
            update RefreshTokenEntity token
               set token.revokedAt = :now
             where token.tokenHash = :tokenHash
               and token.revokedAt is null
               and token.expiresAt > :now
            """)
    int revokeIfActive(@Param("tokenHash") String tokenHash, @Param("now") OffsetDateTime now);
}
