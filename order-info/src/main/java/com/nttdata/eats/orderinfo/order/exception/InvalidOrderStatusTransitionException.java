package com.nttdata.eats.orderinfo.order.exception;

/** 無効な注文ステータス遷移例外。TODO: REQ-009 */
public class InvalidOrderStatusTransitionException extends RuntimeException {
    public InvalidOrderStatusTransitionException(String from, String to) {
        super("無効なステータス遷移: %s → %s".formatted(from, to));
    }
}
