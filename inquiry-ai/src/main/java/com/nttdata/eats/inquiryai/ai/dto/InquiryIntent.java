package com.nttdata.eats.inquiryai.ai.dto;

/** 問い合わせAIが次ターンへ引き継ぐ直前意図。 */
public enum InquiryIntent {
    RECENT_ORDER,
    ORDER_DETAIL,
    DELIVERY_STATUS,
    STORE_STATUS,

    REFUND,
    CANCELLATION,
    COMPLAINT,
    PAYMENT,
    RECEIPT,

    OTHER
}