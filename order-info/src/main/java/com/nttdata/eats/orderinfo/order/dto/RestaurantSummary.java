package com.nttdata.eats.orderinfo.order.dto;

/** GET /api/restaurants レスポンス用サマリー。TODO: REQ-001 飲食店一覧 */
public record RestaurantSummary(
        String restaurantId,
        String restaurantName,
        String address,
        String mainCategory,
        String storeCategory,
        Integer storeAvgPrepTime,
        String status,
        boolean acceptingOrders) {}
