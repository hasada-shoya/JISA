package com.nttdata.eats.inquiryai.ai.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** DBへ永続化せずクライアントと往復する注文選択コンテキスト。 */
public record InquiryConversationContext(
        @Pattern(regexp = InquiryRequest.ORDER_ID_PATTERN)
        String resolvedOrderId,

        @NotNull
        @Size(max = 10)
        List<@NotNull @Valid InquiryOrderCandidate> candidates,

        InquiryIntent lastIntent
) {
    public static InquiryConversationContext empty() {
        return new InquiryConversationContext(null, List.of(), null);
    }
}