package com.nttdata.eats.deliveryapp.delivery.service;

import com.nttdata.eats.deliveryapp.delivery.dto.ActionResult;
import com.nttdata.eats.deliveryapp.delivery.dto.DeliveryAssignmentSummary;

import java.util.List;

/**
 * 配達サービスインターフェース。
 * TODO: REQ-006 配達依頼一覧・受諾
 * TODO: REQ-007 配達開始・完了
 */
public interface DeliveryService {

    /** GET /api/delivery-app/assignments - ログイン配達者の依頼一覧取得 */
    List<DeliveryAssignmentSummary> listAssignments(String courierUserId);

    /** POST /api/delivery-app/accept/{orderId} - 配達受諾 */
    ActionResult acceptDelivery(String courierUserId, String orderId, String selectionRequestId);

    /** POST /api/delivery-app/start-delivery/{orderId} - 配達開始 */
    ActionResult startDelivery(String courierUserId, String orderId);

    /** POST /api/delivery-app/delivery-complete/{orderId} - 配達完了 */
    ActionResult completeDelivery(String courierUserId, String orderId);
}
