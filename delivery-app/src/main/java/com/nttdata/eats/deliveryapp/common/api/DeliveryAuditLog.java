package com.nttdata.eats.deliveryapp.common.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * CloudWatch Logs へのイベント出力ユーティリティ。
 * REQ-006 の配達依頼一覧取得・受諾処理を監査ログとして出力。
 * - GET_ASSIGNMENTS: user_id, 件数
 * - DELIVERY_ACCEPTED: orderId, courierUserId, selectionRequestId
 */
@Component
public class DeliveryAuditLog {

    private static final Logger logger = LoggerFactory.getLogger(DeliveryAuditLog.class);

    /**
     * 配達依頼一覧取得イベントをログ出力。
     *
     * @param courierUserId 配達者ユーザーID
     * @param count         取得件数
     * @param fromCache     キャッシュ from フラグ
     */
    public void logGetAssignments(String courierUserId, int count, boolean fromCache) {
        logger.info(
            "GET_ASSIGNMENTS event: courierUserId={}, count={}, fromCache={}",
            courierUserId, count, fromCache
        );
    }

    /**
     * 配達受諾イベントをログ出力。
     *
     * @param orderId           注文ID
     * @param courierUserId     配達者ユーザーID
     * @param selectionRequestId 選定要求ID
     * @param success           成功フラグ
     */
    public void logDeliveryAccepted(String orderId, String courierUserId, String selectionRequestId, boolean success) {
        logger.info(
            "DELIVERY_ACCEPTED event: orderId={}, courierUserId={}, selectionRequestId={}, success={}",
            orderId, courierUserId, selectionRequestId, success
        );
    }

    /**
     * 配達操作の認可失敗をログ出力。
     *
     * @param operation             操作名
     * @param orderId              注文ID
     * @param courierUserId        JWTから取得した配達者ユーザーID
     * @param assignedCourierUserId DBに保存された配達者ユーザーID
     */
    public void logAuthorizationFailure(
            String operation,
            String orderId,
            String courierUserId,
            String assignedCourierUserId) {
        logger.warn(
            "DELIVERY_AUTHORIZATION_FAILED event: operation={}, orderId={}, courierUserId={}, assignedCourierUserId={}",
            operation, orderId, courierUserId, assignedCourierUserId
        );
    }

    /**
     * キャッシュ無効化イベントをログ出力。
     *
     * @param courierUserId 配達者ユーザーID
     * @param success       無効化成功フラグ
     */
    public void logCacheInvalidation(String courierUserId, boolean success) {
        logger.info("CACHE_INVALIDATION event: courierUserId={}, success={}", courierUserId, success);
    }
}
