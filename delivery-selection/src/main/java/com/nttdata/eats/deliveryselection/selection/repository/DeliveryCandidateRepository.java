package com.nttdata.eats.deliveryselection.selection.repository;

import com.nttdata.eats.deliveryselection.selection.entity.DeliveryCandidateEntity;
import com.nttdata.eats.deliveryselection.selection.entity.DeliveryCandidateId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** TODO: REQ-004 配達員候補管理、REQ-005 承認応答処理 */
public interface DeliveryCandidateRepository extends JpaRepository<DeliveryCandidateEntity, DeliveryCandidateId> {

    boolean existsBySelectionRequestId(String selectionRequestId);

    List<DeliveryCandidateEntity> findByOrderIdAndSelectionStatus(String orderId, String selectionStatus);

    Optional<DeliveryCandidateEntity> findBySelectionRequestIdAndCourierUserId(
            String selectionRequestId, String courierUserId);

        @Query("SELECT dc.courierUserId AS courierId, COUNT(DISTINCT dc.orderId) AS pendingCount "
            + "FROM DeliveryCandidateEntity dc JOIN OrderEntity o ON o.orderId = dc.orderId "
            + "WHERE dc.courierUserId IN :courierIds "
            + "AND dc.selectionStatus = 'CANDIDATE' "
            + "AND o.status = 'DELIVERY_SELECTION_IN_PROGRESS' "
            + "GROUP BY dc.courierUserId")
        List<CourierPendingCandidateStats> findPendingCandidateStats(
            @Param("courierIds") Collection<String> courierIds);

        @Query("SELECT COUNT(DISTINCT dc.orderId) "
            + "FROM DeliveryCandidateEntity dc JOIN OrderEntity o ON o.orderId = dc.orderId "
            + "WHERE dc.courierUserId = :courierId "
            + "AND dc.selectionStatus = 'CANDIDATE' "
            + "AND o.status = 'DELIVERY_SELECTION_IN_PROGRESS'")
        long countPendingCandidates(@Param("courierId") String courierId);
}
