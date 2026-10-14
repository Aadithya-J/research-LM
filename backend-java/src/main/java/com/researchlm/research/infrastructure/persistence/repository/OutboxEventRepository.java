package com.researchlm.research.infrastructure.persistence.repository;

import com.researchlm.research.infrastructure.persistence.entity.OutboxEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEventEntity, UUID> {
    List<OutboxEventEntity> findTop100ByStatusOrderByCreatedAtAsc(String status);

    @Query("""
            select e from OutboxEventEntity e
            where (e.status = 'NEW'
                   and (e.nextRetryAt is null or e.nextRetryAt <= CURRENT_TIMESTAMP))
               or (e.status = 'PUBLISHING' and e.nextRetryAt <= CURRENT_TIMESTAMP)
            order by e.createdAt asc
            """)
    List<OutboxEventEntity> findTop100ReadyToPublish();

    @Modifying
    @Transactional
    @Query("""
            update OutboxEventEntity event
               set event.status = 'PUBLISHING', event.nextRetryAt = :leaseUntil
             where event.id = :eventId
               and ((event.status = 'NEW'
                     and (event.nextRetryAt is null or event.nextRetryAt <= :now))
                    or (event.status = 'PUBLISHING' and event.nextRetryAt <= :now))
            """)
    int claimForPublish(@Param("eventId") UUID eventId,
                        @Param("now") OffsetDateTime now,
                        @Param("leaseUntil") OffsetDateTime leaseUntil);
}
