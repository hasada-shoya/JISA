package com.nttdata.eats.orderinfo.order.dto;

import java.time.LocalDateTime;

/** 消費者キャンセルレスポンス。 */
public record CancelOrderResponse(
        String orderId,
        String status,
        String messageId,
        String message,
        LocalDateTime cancelledAt) {}