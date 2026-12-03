package com.nttdata.eats.inquiryai.ai.service;

import com.nttdata.eats.inquiryai.ai.dto.InquiryRequest;
import com.nttdata.eats.inquiryai.ai.dto.InquiryResponse;

/**
 * AI問合せサービスインターフェース。
 */
public interface InquiryAiService {

    /**
     * 問合せを受け付けて Bedrock で回答を生成する。
     * @param request 問合せリクエスト
     * @return 回答レスポンス
     */
    default InquiryResponse ask(InquiryRequest request) {
        return ask(request, null);
    }

    /**
     * 問合せを受け付けて Bedrock で回答を生成する。
     * @param request 問合せリクエスト
     * @param authorizationHeader Authorization ヘッダ（下流連携時に利用）
     * @return 回答レスポンス
     */
    InquiryResponse ask(InquiryRequest request, String authorizationHeader);
}
