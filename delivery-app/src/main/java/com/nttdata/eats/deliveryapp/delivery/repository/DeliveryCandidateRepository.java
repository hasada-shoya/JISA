package com.nttdata.eats.deliveryapp.delivery.repository;

import com.nttdata.eats.deliveryapp.delivery.dto.DeliveryAssignmentSummary;
import com.nttdata.eats.deliveryapp.delivery.entity.DeliveryCandidateEntity;
import com.nttdata.eats.deliveryapp.delivery.entity.DeliveryCandidateId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

/**
 * delivery_candidates リポジトリ。
 * REQ-006 配達依頼一覧取得・受諾処理対象。
 */
@Repository
public interface DeliveryCandidateRepository extends JpaRepository<DeliveryCandidateEntity, DeliveryCandidateId> {

    /**
     * ログイン配達者の候補一覧を取得（指定状態）。
     * 複数状態対応（CANDIDATE, ACCEPTED 両方の場合）
     */
    List<DeliveryCandidateEntity> findByCourierUserIdAndSelectionStatus(
            String courierUserId, String selectionStatus);

    /**
     * 注文ID・選定リクエストID・配達者IDで候補を取得。
     * GET /api/delivery-app/assignments で restaurant_name 等を取得する際に使用。
     */
    Optional<DeliveryCandidateEntity> findByOrderIdAndSelectionRequestIdAndCourierUserId(
            String orderId, String selectionRequestId, String courierUserId);

    /**
     * 受諾時のロック取得クエリ。
     * SELECT FOR UPDATE で悲観ロック（3秒タイムアウト）。
     * ISOLATION LEVEL: READ COMMITTED。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT dc FROM DeliveryCandidateEntity dc " +
           "WHERE dc.orderId = :orderId " +
           "AND dc.selectionRequestId = :selectionRequestId " +
           "AND dc.courierUserId = :courierUserId")
    Optional<DeliveryCandidateEntity> findForUpdateByOrderIdAndSelectionRequestAndCourier(
            @Param("orderId") String orderId,
            @Param("selectionRequestId") String selectionRequestId,
            @Param("courierUserId") String courierUserId);

    /**
     * 注文IDで受諾済み候補を取得（重複チェック用）。
     */
    Optional<DeliveryCandidateEntity> findByOrderIdAndSelectionStatus(
            String orderId, String selectionStatus);

    /**
     * 配達者の割り当て一覧を orderStatus 付きで取得（REQ-006 orderStatus 対応版）。
     * - orders.status（注文状態）を SELECT に含める
     * - candidates テーブルのみから取得（restaurant_name は restaurant_id で代替）
     * - 最大 100 件
     * 
     * @param courierUserId 配達者ユーザーID
     * @return DeliveryAssignmentSummary リスト（orderStatus を含む）
     */
    @Query("""
        SELECT new com.nttdata.eats.deliveryapp.delivery.dto.DeliveryAssignmentSummary(
            o.orderId,
            o.status,
            o.restaurantId,
            r.restaurantName,
            o.deliveryAddress,
            dc.candidateDistanceKm,
            dc.selectionStatus,
            dc.selectionRequestId,
            dc.rank,
            consumerUser.email,
            restaurantStaff.email,
            dc.estimatedPickupTravelSeconds,
            dc.estimatedDeliveryTravelSeconds
        )
        FROM DeliveryCandidateEntity dc
        JOIN OrderEntity o ON dc.orderId = o.orderId
        JOIN RestaurantEntity r ON o.restaurantId = r.restaurantId
        LEFT JOIN UserEntity consumerUser ON consumerUser.userId = o.consumerUserId
        LEFT JOIN UserEntity restaurantStaff
            ON restaurantStaff.storeId = r.restaurantId AND restaurantStaff.role = 'restaurant'
        WHERE dc.courierUserId = :courierUserId
                    AND (
                        (o.status = 'DELIVERY_SELECTION_IN_PROGRESS' AND dc.selectionStatus = 'CANDIDATE')
                        OR (
                            o.status IN ('DELIVERY_ASSIGNED', 'COOKING_COMPLETED', 'OUT_FOR_DELIVERY')
                            AND o.selectedCourierUserId = :courierUserId
                            AND dc.selectionStatus = 'ACCEPTED'
                        )
                    )
        ORDER BY dc.rank ASC
        """)
    List<DeliveryAssignmentSummary> findAssignmentsByCourierUserIdWithOrderStatus(@Param("courierUserId") String courierUserId);
}
