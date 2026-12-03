package com.nttdata.eats.orderinfo.order.dto;

/** POST /api/orders レスポンス。REQ-002 注文受付 */
public record CreateOrderResponse(String orderId, String orderStatus) {}
