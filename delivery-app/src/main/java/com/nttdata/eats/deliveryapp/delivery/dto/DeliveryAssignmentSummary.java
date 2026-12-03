package com.nttdata.eats.deliveryapp.delivery.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * 配達依頼サマリー DTO。
 * GET /api/delivery-app/assignments のレスポンス要素。
 * - orders, restaurants, delivery_candidates テーブルから取得
 * - Redis キャッシュ対象
 * - orderStatus フィールド追加（REQ-006 orderStatus 対応版）
 */
public record DeliveryAssignmentSummary(
        @JsonProperty("orderId")
        String orderId,

        @JsonProperty("orderStatus")
        String orderStatus,

        @JsonProperty("restaurantId")
        String restaurantId,

        @JsonProperty("restaurantName")
        String restaurantName,

        @JsonProperty("deliveryAddress")
        String deliveryAddress,

        @JsonProperty("distance")
        BigDecimal distance,

        @JsonProperty("selectionStatus")
        String selectionStatus,

        @JsonProperty("selectionRequestId")
        String selectionRequestId,

        @JsonProperty("rank")
        Integer rank,

        @JsonProperty("consumerEmail")
        String consumerEmail,

        @JsonProperty("restaurantEmail")
        String restaurantEmail,

        @JsonProperty("estimatedPickupTravelSeconds")
        Integer estimatedPickupTravelSeconds,

        @JsonProperty("estimatedDeliveryTravelSeconds")
        Integer estimatedDeliveryTravelSeconds,

        @JsonProperty("maxConcurrentDeliveries")
        Integer maxConcurrentDeliveries
) {
        public DeliveryAssignmentSummary {
                estimatedPickupTravelSeconds = normalizeTravelSeconds(estimatedPickupTravelSeconds);
                estimatedDeliveryTravelSeconds = normalizeTravelSeconds(estimatedDeliveryTravelSeconds);
        }

        public DeliveryAssignmentSummary withMaxConcurrentDeliveries(int value) {
                return new DeliveryAssignmentSummary(
                        orderId, orderStatus, restaurantId, restaurantName, deliveryAddress, distance,
                        selectionStatus, selectionRequestId, rank, consumerEmail, restaurantEmail,
                        estimatedPickupTravelSeconds, estimatedDeliveryTravelSeconds, value);
        }

        /** 同時担当上限追加前の呼び出し元との互換用コンストラクタ。 */
        public DeliveryAssignmentSummary(
                        String orderId,
                        String orderStatus,
                        String restaurantId,
                        String restaurantName,
                        String deliveryAddress,
                        BigDecimal distance,
                        String selectionStatus,
                        String selectionRequestId,
                        Integer rank,
                        String consumerEmail,
                        String restaurantEmail,
                        Integer estimatedPickupTravelSeconds,
                        Integer estimatedDeliveryTravelSeconds) {
                this(orderId, orderStatus, restaurantId, restaurantName, deliveryAddress, distance,
                        selectionStatus, selectionRequestId, rank, consumerEmail, restaurantEmail,
                        estimatedPickupTravelSeconds, estimatedDeliveryTravelSeconds, null);
        }

    /** 移動秒数追加前の呼び出し元との互換用コンストラクタ。 */
    public DeliveryAssignmentSummary(
            String orderId,
            String orderStatus,
            String restaurantId,
            String restaurantName,
            String deliveryAddress,
            BigDecimal distance,
            String selectionStatus,
            String selectionRequestId,
            Integer rank,
            String consumerEmail,
            String restaurantEmail) {
        this(orderId, orderStatus, restaurantId, restaurantName, deliveryAddress, distance,
                selectionStatus, selectionRequestId, rank, consumerEmail, restaurantEmail, 0, 0, null);
    }

    /** consumerEmail/restaurantEmail 追加前の呼び出し元との互換用コンストラクタ。 */
    public DeliveryAssignmentSummary(
            String orderId,
            String orderStatus,
            String restaurantId,
            String restaurantName,
            String deliveryAddress,
            BigDecimal distance,
            String selectionStatus,
            String selectionRequestId,
            Integer rank) {
        this(orderId, orderStatus, restaurantId, restaurantName, deliveryAddress, distance,
                selectionStatus, selectionRequestId, rank, null, null, 0, 0, null);
    }

        private static int normalizeTravelSeconds(Integer value) {
                if (value == null) {
                        return 0;
                }
                if (value < 0) {
                        throw new IllegalArgumentException("Travel seconds must be non-negative.");
                }
                return value;
        }
}
