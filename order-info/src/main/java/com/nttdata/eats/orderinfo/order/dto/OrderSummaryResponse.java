package com.nttdata.eats.orderinfo.order.dto;

/** GET /api/orders レスポンス。REQ-004 注文状況一覧 */
public record OrderSummaryResponse(
        String orderId,
        String orderStatus,   // OpenAPI OrderStatus enum
        String orderedAt) {}  // ISO-8601 文字列
