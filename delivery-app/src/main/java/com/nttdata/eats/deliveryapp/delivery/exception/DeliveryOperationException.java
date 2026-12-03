package com.nttdata.eats.deliveryapp.delivery.exception;

import org.springframework.http.HttpStatus;

/**
 * 配達操作例外。
 * TODO: REQ-006 重複受諾 MSG-DELIVERY-002、REQ-007 状態不整合 MSG-ORDER-005
 */
public class DeliveryOperationException extends RuntimeException {

    public enum ErrorType {
        DUPLICATE_ACCEPTANCE,      // MSG-DELIVERY-002
        COURIER_CAPACITY_EXCEEDED, // MSG-DELIVERY-006
        INVALID_STATUS_TRANSITION, // MSG-ORDER-005
        ORDER_NOT_FOUND,           // MSG-ORDER-004
        FORBIDDEN                  // MSG-AUTH-003
    }

    private final ErrorType errorType;
    private final String messageId;
    private final HttpStatus httpStatus;

    public DeliveryOperationException(ErrorType errorType, String messageId, String message, HttpStatus httpStatus) {
        super(message);
        this.errorType = errorType;
        this.messageId = messageId;
        this.httpStatus = httpStatus;
    }

    public ErrorType getErrorType() { return errorType; }
    public String getMessageId() { return messageId; }
    public HttpStatus getHttpStatus() { return httpStatus; }
}
