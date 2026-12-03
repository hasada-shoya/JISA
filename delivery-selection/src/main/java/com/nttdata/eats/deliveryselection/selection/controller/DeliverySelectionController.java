package com.nttdata.eats.deliveryselection.selection.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * delivery-selection 内部管理用コントローラー。
 * 主な処理は SQS ポーリングによる非同期処理だが、ヘルスチェック・運用確認用APIを提供する。
 * パス: /api/delivery-selection*
 * TODO: REQ-010 運用確認用API（候補状態照会など）をLL設計で定義すること
 */
@RestController
@RequestMapping("/api/delivery-selection")
public class DeliverySelectionController {

    /**
     * GET /api/delivery-selection/health - サービス稼働確認用。
     * Internal ALB ヘルスチェックは /actuator/health が主経路だが補助的なエンドポイント。
     * TODO: REQ-010 必要に応じてLL設計で追加エンドポイントを定義
     */
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("delivery-selection OK");
    }
}
