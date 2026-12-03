package com.nttdata.eats.orderinfo.order.repository;

import com.nttdata.eats.orderinfo.order.entity.OrderItemEntity;
import com.nttdata.eats.orderinfo.order.entity.OrderItemId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** TODO: REQ-003 注文明細保存・取得 */
public interface OrderItemRepository extends JpaRepository<OrderItemEntity, OrderItemId> {

    List<OrderItemEntity> findByOrderIdOrderByLineNoAsc(String orderId);
}
