package com.nttdata.eats.deliveryselection.selection.repository;

import com.nttdata.eats.deliveryselection.selection.entity.OrderEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * orders テーブルリポジトリ（読み取り専用）。
 * REQ-010: 配達員の進行中配達数カウントに使用する。
 */
public interface OrderRepository extends JpaRepository<OrderEntity, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OrderEntity o WHERE o.orderId = :orderId")
    Optional<OrderEntity> findByOrderIdForUpdate(@Param("orderId") String orderId);

    /**
     * 指定配達員の進行中配達数を返す。
     * 進行中: DELIVERY_ASSIGNED / COOKING_COMPLETED / OUT_FOR_DELIVERY
     */
    @Query("SELECT COUNT(o) FROM OrderEntity o "
            + "WHERE o.selectedCourierUserId = :courierId "
            + "AND o.status IN ('DELIVERY_ASSIGNED', 'COOKING_COMPLETED', 'OUT_FOR_DELIVERY')")
    long countActiveDeliveries(@Param("courierId") String courierId);

        /** 候補配達員の負荷と最終配達完了時刻を一括取得する。 */
        @Query("SELECT o.selectedCourierUserId AS courierId, "
            + "SUM(CASE WHEN o.status IN ('DELIVERY_ASSIGNED', 'COOKING_COMPLETED', 'OUT_FOR_DELIVERY') "
            + "THEN 1 ELSE 0 END) AS activeCount, "
            + "MAX(o.deliveredAt) AS lastDeliveredAt "
            + "FROM OrderEntity o "
            + "WHERE o.selectedCourierUserId IN :courierIds "
            + "GROUP BY o.selectedCourierUserId")
        List<CourierDeliveryStats> findDeliveryStats(@Param("courierIds") Collection<String> courierIds);

    /** 指定ステータスリストに該当する注文を取得する（テスト補助用）。 */
    List<OrderEntity> findByStatusIn(List<String> statuses);
}
