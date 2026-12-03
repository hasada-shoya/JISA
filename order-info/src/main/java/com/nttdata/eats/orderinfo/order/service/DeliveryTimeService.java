package com.nttdata.eats.orderinfo.order.service;

import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryRequest;
import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryResponse;

/**
 * 配達時間予測サービスインターフェース。
 * TODO: REQ-003 SageMaker 呼び出しによる配達時間予測
 */
public interface DeliveryTimeService {

    EstimateDeliveryResponse estimate(EstimateDeliveryRequest request);
}
