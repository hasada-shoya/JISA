package com.nttdata.eats.orderinfo.order.exception;

/** 注文へのアクセス権限なし例外。TODO: REQ-009 */
public class OrderAccessForbiddenException extends RuntimeException {
    public OrderAccessForbiddenException(String orderId) {
        super("注文へのアクセス権限がありません: orderId=" + orderId);
    }
}
