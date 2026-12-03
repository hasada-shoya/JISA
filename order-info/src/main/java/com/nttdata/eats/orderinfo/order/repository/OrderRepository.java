package com.nttdata.eats.orderinfo.order.repository;

import com.nttdata.eats.orderinfo.order.entity.OrderEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** TODO: REQ-003 注文保存・取得、REQ-009 ステータス更新 */
public interface OrderRepository extends JpaRepository<OrderEntity, String> {

    boolean existsByConsumerUserId(String consumerUserId);

    Optional<OrderEntity> findByOrderIdAndConsumerUserId(String orderId, String consumerUserId);

    Optional<OrderEntity> findByIdempotencyKey(String idempotencyKey);

        @Query(value = """
            SELECT hashtextextended(:idempotencyKey, 0)
            FROM pg_advisory_xact_lock(hashtextextended(:idempotencyKey, 0))
            """, nativeQuery = true)
        Long lockIdempotencyKey(@Param("idempotencyKey") String idempotencyKey);

    List<OrderEntity> findByConsumerUserIdOrderByCreatedAtDesc(String consumerUserId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrderEntity o where o.orderId = :orderId")
    Optional<OrderEntity> findByOrderIdForUpdate(@Param("orderId") String orderId);

    @Modifying
    @Query(value = "DELETE FROM delivery_candidates WHERE order_id = :orderId", nativeQuery = true)
    int deleteDeliveryCandidatesByOrderId(@Param("orderId") String orderId);
}
