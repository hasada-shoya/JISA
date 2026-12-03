package com.nttdata.eats.deliveryapp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * delivery-app ECS サービス エントリーポイント。
 * CFn: DeliveryAppTaskDefinition, port 8084
 * 主な責務: 配達者向け業務API (REQ-006, REQ-007)
 *   - GET /api/delivery-app/assignments (配達依頼一覧)
 *   - POST /api/delivery-app/accept/{orderId} (配達受諾)
 *   - POST /api/delivery-app/start-delivery/{orderId} (配達開始)
 *   - POST /api/delivery-app/delivery-complete/{orderId} (配達完了)
 */
@SpringBootApplication
public class DeliveryAppApplication {
    public static void main(String[] args) {
        SpringApplication.run(DeliveryAppApplication.class, args);
    }
}
