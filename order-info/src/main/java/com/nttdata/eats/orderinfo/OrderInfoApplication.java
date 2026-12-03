package com.nttdata.eats.orderinfo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * order-info ECS サービス起動クラス。
 * ポート: 8080 / ALB パス: /api/restaurants*
 *
 * 主要責務:
 * - REQ-001: 飲食店一覧・商品一覧取得
 * - REQ-003: 注文作成・SQS(DeliverySelectionQueue)送信・SageMaker配達時間予測
 * - REQ-009: 注文ステータス照会・受取完了
 */
@SpringBootApplication
@EnableScheduling
public class OrderInfoApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderInfoApplication.class, args);
    }
}
