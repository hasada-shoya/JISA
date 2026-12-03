package com.nttdata.eats.deliveryselection.sqs;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * SQS FIFO メッセージのペイロード定義。
 * order-info が送信し、delivery-selection がポーリングで受信する。
 * TODO: REQ-010 メッセージ内容は注文承諾後に order-info から送信される
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DeliverySelectionMessage(
        /** 注文ID（メッセージグループIDとして使用） */
        String orderId,
        /** 選定リクエストID（重複排除キー） */
        String selectionRequestId,
        /** 配送元店舗住所 */
        String storeAddress,
        /** 配送元緯度 */
        double storeLat,
        /** 配送元経度 */
        double storeLon,
        /** 配送先住所。互換のため legacy key: deliveryAddress も受け付ける */
        @JsonAlias("deliveryAddress")
        String customerAddress,
        /** 配送先緯度 */
        double customerLat,
        /** 配送先経度 */
        double customerLon,
        /** 注文品目 */
        List<OrderItem> items,
        /** メッセージ作成日時（ISO-8601） */
        String timestamp
) {
    /** 注文品目の内部レコード */
    public record OrderItem(
            String productId,
            String productName,
            int quantity
    ) {}
}
