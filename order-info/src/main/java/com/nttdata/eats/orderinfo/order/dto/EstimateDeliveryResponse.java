package com.nttdata.eats.orderinfo.order.dto;

/**
 * POST /api/orders/delivery-estimate レスポンス。REQ-003 SageMaker 配達時間予測
 * レスポンス仕様は LS設計書 api-detail-design.md の 6.1 節参照
 */
public record EstimateDeliveryResponse(
        /** 予測配達時間（分数）。フォールバック時は45。 */
        int estimatedDeliveryMinutes,
        
        /** フォールバック利用有無。SageMaker 失敗時 true。 */
        boolean fallbackUsed,
        
        /** メッセージID。通常は null。 */
        String messageId) {
}
