package com.nttdata.eats.restaurantapp.restaurant.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 飲食店向け注文サマリー DTO。
 * GET /api/restaurant-app/{restaurantId}/orders のレスポンス要素。
 * TODO: REQ-005 orders + order_items テーブルから取得
 */
public record RestaurantOrderSummary(
        String orderId,
        String restaurantId,
        String consumerId,
        int totalAmount,
        String status,
        List<OrderItemSummary> items,
        String createdAt,
        String consumerEmail,
        String courierEmail,
        List<CourierCandidateSummary> courierCandidates
) {
    /** consumerEmail/courierEmail 追加前の呼び出し元との互換用コンストラクタ。 */
    public RestaurantOrderSummary(
            String orderId,
            String restaurantId,
            String consumerId,
            int totalAmount,
            String status,
            List<OrderItemSummary> items,
            String createdAt) {
                this(orderId, restaurantId, consumerId, totalAmount, status, items, createdAt, null, null, List.of());
    }

        public record CourierCandidateSummary(int rank, String courierEmail, BigDecimal distanceKm) {}

    public record OrderItemSummary(
            String productId,
            String productName,
            int quantity,
            double unitPrice
    ) {}
}
