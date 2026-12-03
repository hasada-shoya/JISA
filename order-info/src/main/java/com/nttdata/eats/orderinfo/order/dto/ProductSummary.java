package com.nttdata.eats.orderinfo.order.dto;

import java.math.BigDecimal;

/** GET /api/restaurants/{restaurantId}/products レスポンス用サマリー。TODO: REQ-001 商品一覧 */
public record ProductSummary(
        String productId,
        String productName,
        BigDecimal unitPrice,
        int stockQuantity,
        boolean availableFlag,
        String imageUrl) {}
