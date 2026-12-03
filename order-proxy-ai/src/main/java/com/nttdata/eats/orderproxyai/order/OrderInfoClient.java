package com.nttdata.eats.orderproxyai.order;

import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyResponse;
import java.util.List;

/**
 * order-info サービスへの内部クライアントインターフェース。
 * order-proxy-ai が注文確定時に ALB 経由で order-info の POST /api/orders を呼び出す。
 * cfn-template.yaml: HttpApiInternalAlbIntegration → InternalAlbOrderRule (Priority 10)
 * TODO: REQ-009 注文確定フローをLL設計で実装
 */
public interface OrderInfoClient {

    /**
     * order-info に注文を作成する。
     * @param candidate 確定する注文候補
     * @param authorizationHeader 転送する Authorization ヘッダー（JWT）
     * @return 作成された注文ID
     */
    default String createOrder(
            OrderProxyResponse.OrderCandidate candidate,
            String authorizationHeader) {
        return createOrder(candidate, authorizationHeader, null);
    }

    /** 一意な冪等キーを付けてorder-infoへ注文を作成する。 */
        default String createOrder(
            OrderProxyResponse.OrderCandidate candidate,
            String authorizationHeader,
            String idempotencyKey) {
        return createOrder(
            new OrderSubmission(
                candidate.restaurantId(),
                List.of(new OrderItem(candidate.menuId(), candidate.quantity()))),
            authorizationHeader,
            idempotencyKey);
        }

        /** 全品目を一つの冪等な注文としてorder-infoへ作成する。 */
        String createOrder(
            OrderSubmission submission,
            String authorizationHeader,
            String idempotencyKey);

        record OrderSubmission(String merchantId, List<OrderItem> items) {}

        record OrderItem(String itemId, int quantity) {}
}
