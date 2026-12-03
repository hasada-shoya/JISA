package com.nttdata.eats.inquiryai.common.api;

/**
 * API エラーレスポンス。
 */
public record ErrorResponse(
        String messageId,
        String message,
        String traceId
) {}
