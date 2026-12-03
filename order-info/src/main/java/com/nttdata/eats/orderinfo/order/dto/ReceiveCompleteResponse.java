package com.nttdata.eats.orderinfo.order.dto;

import java.time.LocalDateTime;

/** POST /api/orders/{orderId}/receive-complete レスポンス。REQ-007 受取完了 */
public record ReceiveCompleteResponse(
        String orderId,
        String status,
        String messageId,
        String message,
        String timestamp,
        LocalDateTime receivedAt
) {}
