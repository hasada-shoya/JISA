package com.nttdata.eats.deliveryapp.delivery.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

/**
 * 操作結果 DTO。
 * 配達受諾のレスポンスで使用。
 * - messageId: MSG-DELIVERY-003（受諾成功）等
 * - orderId, status, selectedCourierUserId, selectionCompletedAt: 受諾詳細
 */
public record ActionResult(
        @JsonProperty("messageId")
        String messageId,

        @JsonProperty("orderId")
        String orderId,

        @JsonProperty("status")
        String status,

        @JsonProperty("selectedCourierUserId")
        String selectedCourierUserId,

        @JsonProperty("selectionCompletedAt")
        Instant selectionCompletedAt
) {}
