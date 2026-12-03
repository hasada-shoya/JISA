package com.nttdata.eats.orderinfo.order.exception;

/** 注文登録の冪等キーが入力制約を満たさない場合の例外。 */
public class IdempotencyKeyValidationException extends RuntimeException {
    public IdempotencyKeyValidationException(String message) {
        super(message);
    }
}