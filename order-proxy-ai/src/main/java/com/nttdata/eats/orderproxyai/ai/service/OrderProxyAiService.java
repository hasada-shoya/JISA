package com.nttdata.eats.orderproxyai.ai.service;

import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyRequest;
import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyResponse;

/**
 * 注文代行AIサービスインターフェース。
 * REQ-009 独立スライスとして Bedrock 意図解析と候補生成を提供する。
 */
public interface OrderProxyAiService {

    /**
     * 自然文から注文候補を生成する。
     * @param request 自然文リクエスト
     * @return 注文候補リスト
     */
    OrderProxyResponse generateCandidates(OrderProxyRequest request);
}
