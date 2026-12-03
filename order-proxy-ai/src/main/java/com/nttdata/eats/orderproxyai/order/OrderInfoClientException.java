package com.nttdata.eats.orderproxyai.order;

import com.nttdata.eats.orderproxyai.ai.exception.AiOrderException;

/** order-info失敗時に注文未作成が確定しているかを伝える。 */
public class OrderInfoClientException extends AiOrderException {

    public enum Outcome {
        NOT_CREATED,
        UNKNOWN
    }

    private final Outcome outcome;

    public OrderInfoClientException(
            String messageId,
            String message,
            Throwable cause,
            Outcome outcome) {
        super(ErrorType.ORDER_CREATION_FAILURE, messageId, message, cause);
        this.outcome = outcome;
    }

    public Outcome getOutcome() {
        return outcome;
    }
}