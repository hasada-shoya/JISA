package com.nttdata.eats.inquiryai.ai.dto;

/**
 * AI問合せレスポンス DTO。
 */
public record InquiryResponse(
        String messageId,
                String answer,
                InquiryConversationContext context
) {
        public InquiryResponse(String messageId, String answer) {
                this(messageId, answer, InquiryConversationContext.empty());
        }
}
