package com.nttdata.eats.orderinfo.order.exception;

/** 配達時間予測の入力不備例外。REQ-003。 */
public class DeliveryEstimateInputException extends RuntimeException {

    public DeliveryEstimateInputException(String message) {
        super(message);
    }
}