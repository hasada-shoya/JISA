package com.nttdata.eats.orderinfo.order.exception;

/** 在庫不足例外。REQ-002 */
public class StockShortageException extends RuntimeException {
    public StockShortageException(String message) {
        super(message);
    }
}