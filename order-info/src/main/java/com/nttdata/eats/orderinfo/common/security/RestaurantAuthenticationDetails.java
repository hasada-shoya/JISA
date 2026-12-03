package com.nttdata.eats.orderinfo.common.security;

/**
 * 認証済みユーザーの店舗スコープ情報。
 */
public record RestaurantAuthenticationDetails(String restaurantId) {
}