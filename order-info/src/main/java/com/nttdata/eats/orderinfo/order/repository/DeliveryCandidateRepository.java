package com.nttdata.eats.orderinfo.order.repository;

import com.nttdata.eats.orderinfo.order.entity.DeliveryCandidateEntity;
import com.nttdata.eats.orderinfo.order.entity.DeliveryCandidateId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** delivery_candidates 参照リポジトリ（注文状況画面の配達員候補表示用）。 */
public interface DeliveryCandidateRepository extends JpaRepository<DeliveryCandidateEntity, DeliveryCandidateId> {

    List<DeliveryCandidateEntity> findByOrderIdOrderByRankAsc(String orderId);
}
