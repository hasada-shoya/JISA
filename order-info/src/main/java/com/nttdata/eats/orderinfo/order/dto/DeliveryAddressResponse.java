package com.nttdata.eats.orderinfo.order.dto;

/** GET /api/orders/delivery-address レスポンス。REQ-002 注文確認画面の既定配達先表示 */
public record DeliveryAddressResponse(String deliveryAddress) {}
