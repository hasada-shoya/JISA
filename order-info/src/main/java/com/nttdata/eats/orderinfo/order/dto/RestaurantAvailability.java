package com.nttdata.eats.orderinfo.order.dto;

/** GET /api/restaurants/{restaurantId}/availability レスポンス。 */
public record RestaurantAvailability(String restaurantId, boolean acceptingOrders) {}