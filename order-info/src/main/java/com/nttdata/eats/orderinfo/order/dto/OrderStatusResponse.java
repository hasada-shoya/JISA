package com.nttdata.eats.orderinfo.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** GET /api/orders/{orderId} レスポンス。REQ-004 注文状況照会 */
public record OrderStatusResponse(
        String orderId,
        String status,
        String restaurantId,
        boolean cancelable,
        List<StatusTimelineEntry> statusTimeline,
        String selectedCourierUserId,
        String cancellationMessageId,
        String deliveryAddress,
        String paymentMethod,
        Integer predictedDeliveryMinutes,
        String restaurantName,
        String restaurantEmail,
        String courierEmail,
        List<CourierCandidateSummary> courierCandidates,
        List<OrderItemSummary> items) {

    public record StatusTimelineEntry(
            String status,
            LocalDateTime changedAt) {}

    /** 配達員選定中に候補として挙がっている配達員（未受諾）の表示用サマリー。 */
    public record CourierCandidateSummary(
            int rank,
            String courierEmail,
            BigDecimal distanceKm) {}

    public record OrderItemSummary(
            String itemId,
            String itemName,
            BigDecimal unitPrice,
            int quantity) {}
}
