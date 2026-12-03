package com.nttdata.eats.orderproxyai.ai.exception;

/**
 * 注文代行AI例外。
 * TODO: REQ-009 MSG-AIO-001（候補生成失敗）、MSG-AIO-002（メニューなし）
 */
public class AiOrderException extends RuntimeException {

    public enum ErrorType {
        PROHIBITED_INPUT,
        MENU_NOT_FOUND,
        BEDROCK_FAILURE,
        SAGEMAKER_FAILURE,
        ORDER_CREATION_FAILURE
    }

    private final ErrorType errorType;
    private final String messageId;

    public AiOrderException(ErrorType errorType, String messageId, String message) {
        super(message);
        this.errorType = errorType;
        this.messageId = messageId;
    }

    public AiOrderException(ErrorType errorType, String messageId, String message, Throwable cause) {
        super(message, cause);
        this.errorType = errorType;
        this.messageId = messageId;
    }

    public ErrorType getErrorType() { return errorType; }
    public String getMessageId() { return messageId; }
}
