package com.nttdata.eats.orderinfo.order.repository;

import com.nttdata.eats.orderinfo.order.entity.ConsumerDeliveryProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** TODO: REQ-003 配達先プロフィール取得 */
public interface ConsumerDeliveryProfileRepository extends JpaRepository<ConsumerDeliveryProfileEntity, String> {
}
