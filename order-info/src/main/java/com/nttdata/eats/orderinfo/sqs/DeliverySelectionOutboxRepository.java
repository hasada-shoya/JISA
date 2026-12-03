package com.nttdata.eats.orderinfo.sqs;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 配達員選定Outboxの永続化と再送対象取得を行う。 */
public interface DeliverySelectionOutboxRepository
        extends JpaRepository<DeliverySelectionOutboxEntity, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT event
              FROM DeliverySelectionOutboxEntity event
             WHERE event.status = 'PENDING'
               AND event.availableAt <= :now
             ORDER BY event.createdAt
            """)
    List<DeliverySelectionOutboxEntity> findPendingForUpdate(
            @Param("now") LocalDateTime now,
            Pageable pageable);
}
