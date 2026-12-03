package com.nttdata.eats.orderinfo.order.exception;

/** 重複注文送信例外。TODO: REQ-003 */
public class DuplicateSubmissionException extends RuntimeException {
    public DuplicateSubmissionException(String message) {
        super(message);
    }
}
