package com.nttdata.eats.deliveryselection;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * delivery-selection ECS サービス起動クラス。
 * ポート: 8081 / ALB パス: /api/delivery-selection*
 *
 * 主要責務:
 * - REQ-004: SQS (DeliverySelectionQueue) ポーリングによる配達員選定処理
 * - REQ-005: 配達員承認応答の処理
 */
@SpringBootApplication
@EnableScheduling
public class DeliverySelectionApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeliverySelectionApplication.class, args);
    }
}
