package com.nttdata.eats.orderinfo.order.exception;

/** 複数店舗商品混在例外。REQ-002 */
public class MultiStoreOrderException extends RuntimeException {
    public MultiStoreOrderException(String message) {
        super(message);
    }
}