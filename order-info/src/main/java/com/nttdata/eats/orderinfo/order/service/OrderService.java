package com.nttdata.eats.orderinfo.order.service;

import com.nttdata.eats.orderinfo.order.dto.*;
import java.util.List;

/**
 * 注文サービスインターフェース。
 * TODO: REQ-003 注文作成・SQS送信、REQ-009 ステータス照会・受取完了
 */
public interface OrderService {

    /** 消費者の注文一覧を取得する。REQ-004 */
    List<OrderSummaryResponse> getOrders(String consumerUserId);

    /** 注文を作成し SQS(DeliverySelectionQueue) にメッセージ送信する。 */
    CreateOrderResponse createOrder(String consumerUserId, CreateOrderRequest request);

        /** 冪等キーを一意保存して注文を作成し、再送時は同じ注文IDを返す。 */
        CreateOrderResponse createOrder(
            String consumerUserId,
            CreateOrderRequest request,
            String idempotencyKey);

    /** 注文ステータスを取得する。 */
    OrderStatusResponse getOrderStatus(String consumerUserId, String orderId);

    /** ログイン利用者の既定配達先住所を取得する。未登録の場合は null を返す。 */
    DeliveryAddressResponse getDefaultDeliveryAddress(String consumerUserId);

    /** 受取完了処理。ステータスを RECEIVED に更新する。 */
    ReceiveCompleteResponse receiveComplete(String consumerUserId, String orderId);

    /** 消費者本人の注文をキャンセルし、有限在庫を復元する。 */
    CancelOrderResponse cancelOrderByConsumer(String consumerUserId, String orderId);

    /** 店舗承諾と配達員選定開始を一括実行する。 */
    void acceptOrderFromRestaurant(String cognitoSub, String orderId);

    /**
     * 配達員選定を開始する（REQ-005: 店舗承諾後に呼び出す）。
     * 注文ステータスを DELIVERY_SELECTION_IN_PROGRESS に遷移させ、
     * DeliverySelectionQueue に選定リクエストメッセージを送信する。
     *
     * @param orderId 対象注文ID
     * @throws com.nttdata.eats.orderinfo.order.exception.OrderNotFoundException 注文が存在しない場合
     * @throws com.nttdata.eats.orderinfo.order.exception.InvalidOrderStatusTransitionException ステータスが STORE_ACCEPTED でない場合
     */
    void startDeliverySelection(String orderId);

    /**
     * 配達員候補なしまたは選定タイムアウト時に注文をシステムキャンセルする。
     *
     * @return 今回の呼び出しでキャンセルへ遷移した場合は true
     */
    boolean cancelDeliverySelection(String orderId, String selectionRequestId, String reasonCode);
}

