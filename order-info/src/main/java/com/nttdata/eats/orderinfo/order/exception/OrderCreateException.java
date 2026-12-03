package com.nttdata.eats.orderinfo.order.exception;

/** 注文登録失敗例外。REQ-002 */
public class OrderCreateException extends RuntimeException {
    public OrderCreateException(String message) {
        super(message);
    }

    public OrderCreateException(String message, Throwable cause) {
        super(message, cause);
    }
}