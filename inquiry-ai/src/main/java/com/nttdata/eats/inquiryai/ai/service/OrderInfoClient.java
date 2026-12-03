package com.nttdata.eats.inquiryai.ai.service;

import software.amazon.awssdk.core.document.Document;

/**
 * order-info 連携クライアント。
 */
public interface OrderInfoClient {

    /**
     * order-info から注文情報を照会する。
     * @param orderId 注文ID
     * @param authorizationHeader Authorization ヘッダ
     * @return 回答生成に渡す注文情報コンテキスト
     */
    Document getRecentOrders(int limit, String authorizationHeader);

    Document getOrderStatus(String orderId, String authorizationHeader);
}
