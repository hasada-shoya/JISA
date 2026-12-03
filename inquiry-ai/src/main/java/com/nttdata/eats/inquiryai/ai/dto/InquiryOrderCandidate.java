package com.nttdata.eats.inquiryai.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 前ターンで提示した本人注文候補。 */
public record InquiryOrderCandidate(
        @NotBlank
        @Pattern(regexp = InquiryRequest.ORDER_ID_PATTERN)
        String orderId,

        @NotBlank
        String orderedAt

) {}