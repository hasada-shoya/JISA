package com.nttdata.eats.inquiryai.ai.exception;

/**
 * AI問合せ例外。
 */
public class AiInquiryException extends RuntimeException {

    public enum ErrorType {
        PROHIBITED_INPUT,
        BEDROCK_FAILURE,
        TIMEOUT
    }

    private final ErrorType errorType;
    private final String messageId;

    public AiInquiryException(ErrorType errorType, String messageId, String message) {
        super(message);
        this.errorType = errorType;
        this.messageId = messageId;
    }

    public AiInquiryException(ErrorType errorType, String messageId, String message, Throwable cause) {
        super(message, cause);
        this.errorType = errorType;
        this.messageId = messageId;
    }

    public ErrorType getErrorType() { return errorType; }
    public String getMessageId() { return messageId; }
}
