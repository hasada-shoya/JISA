package com.nttdata.eats.orderinfo.sqs;

import java.util.List;

/**
 * DeliverySelectionQueue (FIFO) 送信メッセージ形式。
 * order-info が送信し、delivery-selection がポーリングで受信する。
 * REQ-010: delivery-selection の DeliverySelectionMessage と同一スキーマ。
 *
 * @param orderId            注文ID（MessageGroupId として使用）
 * @param selectionRequestId 選定リクエストID（MessageDeduplicationId として使用）
 * @param storeAddress       店舗住所
 * @param storeLat           店舗緯度
 * @param storeLon           店舗経度
 * @param customerAddress    配達先住所
 * @param customerLat        配達先緯度
 * @param customerLon        配達先経度
 * @param items              注文品目リスト
 * @param timestamp          メッセージ作成日時（ISO-8601）
 */
public record DeliverySelectionMessage(
        String orderId,
        String selectionRequestId,
        String storeAddress,
        double storeLat,
        double storeLon,
        String customerAddress,
        double customerLat,
        double customerLon,
        List<OrderItem> items,
        String timestamp
) {
    /** 注文品目の内部レコード。 */
    public record OrderItem(
            String productId,
            String productName,
            int quantity
    ) {}
}

