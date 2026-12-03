package com.nttdata.eats.orderinfo.order.exception;

/** 注文が見つからない場合の例外。TODO: REQ-009 */
public class OrderNotFoundException extends RuntimeException {
    public OrderNotFoundException(String orderId) {
        super("注文が見つかりません: orderId=" + orderId);
    }
}
