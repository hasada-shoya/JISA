package com.nttdata.eats.inquiryai.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;

/**
 * AI問合せリクエスト DTO。
 */
public record InquiryRequest(

        @Pattern(
            regexp = ORDER_ID_PATTERN,
            message = "orderId は UUID または ORD-YYYYMMDD-999 形式で入力してください。")
        String orderId,

        @NotBlank(message = "質問を入力してください。")
        @Size(max = 1000, message = "質問は1000文字以内で入力してください。")
        String question,

        @Valid
        InquiryConversationContext context
        
) {
    public static final String ORDER_ID_PATTERN = "^(?:ORD-\\d{8}-\\d{3}|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12})$";

    public InquiryRequest(String orderId, String question) {
        this(orderId, question, null);
    }
}
