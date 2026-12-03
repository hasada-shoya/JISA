package com.nttdata.eats.orderproxyai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * order-proxy-ai ECS サービス エントリーポイント。
 * CFn: OrderProxyAiTaskDefinition, port 8083
 * 主な責務:
 *   - POST /api/order-proxy-ai/chat (REQ-009)
 *   - Bedrock 意図解析 + 候補生成 (BedrockVpce)
 *   - /api/orders 連携クライアントは実装済み（実行経路への接続は未完了）
 *   - SageMaker 直接実行（order-proxy-ai 側）は未実装
 */
@SpringBootApplication
public class OrderProxyAiApplication {
    public static void main(String[] args) {
        SpringApplication.run(OrderProxyAiApplication.class, args);
    }
}
