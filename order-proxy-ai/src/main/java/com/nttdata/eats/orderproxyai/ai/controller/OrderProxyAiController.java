package com.nttdata.eats.orderproxyai.ai.controller;

import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyRequest;
import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyResponse;
import com.nttdata.eats.orderproxyai.ai.service.OrderProxyAiService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 注文代行AIコントローラー。
 * パス: /api/order-proxy-ai/chat
 * ALB: InternalAlbOrderProxyAiRule, Priority 40
 */
@RestController
@RequestMapping("/api/order-proxy-ai")
public class OrderProxyAiController {

    private final OrderProxyAiService orderProxyAiService;

    public OrderProxyAiController(OrderProxyAiService orderProxyAiService) {
        this.orderProxyAiService = orderProxyAiService;
    }

    /**
     * POST /api/order-proxy-ai/chat - 注文候補生成。
        * Bedrock 意図解析と候補生成のみを実行する。
        * 配達時間予測と注文確定はサイクル1依存のため本APIでは扱わない。
     */
    @PostMapping("/chat")
    public ResponseEntity<OrderProxyResponse> chat(@Valid @RequestBody OrderProxyRequest request) {
        return ResponseEntity.ok(orderProxyAiService.generateCandidates(request));
    }
}
