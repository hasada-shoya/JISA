package com.nttdata.eats.deliveryapp.delivery.repository;

import com.nttdata.eats.deliveryapp.delivery.entity.OrderEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * orders リポジトリ（delivery-app用）。
 * TODO: REQ-007 配達状態更新
 */
@Repository
public interface OrderRepository extends JpaRepository<OrderEntity, String> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from OrderEntity o where o.orderId = :orderId")
	Optional<OrderEntity> findByOrderIdForUpdate(@Param("orderId") String orderId);

	@Query("SELECT COUNT(o) FROM OrderEntity o "
			+ "WHERE o.selectedCourierUserId = :courierUserId "
			+ "AND o.status IN ('DELIVERY_ASSIGNED', 'COOKING_COMPLETED', 'OUT_FOR_DELIVERY')")
	long countActiveDeliveries(@Param("courierUserId") String courierUserId);
}
