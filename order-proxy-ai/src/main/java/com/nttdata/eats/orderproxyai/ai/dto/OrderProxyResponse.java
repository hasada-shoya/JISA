package com.nttdata.eats.orderproxyai.ai.dto;

import java.util.List;

/**
 * 注文代行AI レスポンス DTO。
 * TODO: REQ-009 複数候補を提示し、消費者が選択してから POST /api/orders で確定
 */
public record OrderProxyResponse(
        String messageId,
        String status,
        List<OrderCandidate> candidates,
        String note,
        String timestamp
) {
    /**
     * 注文候補。
     */
    public record OrderCandidate(
            String candidateId,
            String menuId,
            String menuName,
            int quantity,
            double unitPrice,
            double estimatedSubtotal,
            String restaurantId,
            String restaurantName,
            String restaurantAddress,
            double estimatedTotalPrice
    ) {}
}
