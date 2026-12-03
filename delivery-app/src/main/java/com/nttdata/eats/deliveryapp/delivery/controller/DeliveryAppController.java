package com.nttdata.eats.deliveryapp.delivery.controller;

import com.nttdata.eats.deliveryapp.delivery.dto.ActionResult;
import com.nttdata.eats.deliveryapp.delivery.dto.DeliveryAssignmentSummary;
import com.nttdata.eats.deliveryapp.delivery.exception.DeliveryOperationException;
import com.nttdata.eats.deliveryapp.delivery.service.DeliveryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 配達者向け業務コントローラー。
 * パス: /api/delivery-app*
 * ALB: InternalAlbDeliveryAppRule, Priority 50
 * REQ-006: 配達依頼一覧・受諾
 */
@RestController
@RequestMapping("/api/delivery-app")
public class DeliveryAppController {

    private final DeliveryService deliveryService;

    public DeliveryAppController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    /**
     * GET /api/delivery-app/assignments - 配達依頼一覧取得。
     * ログイン配達者に割り当てられた配達候補一覧を取得。
     * - キャッシュ: Redis 60 秒
     * - 最大件数: 100 件
     *
     * @param courierUserId 配達者ユーザーID（JWT から抽出）
     * @return HTTP 200 + DeliveryAssignmentSummary 配列
     *         HTTP 401 + MSG-AUTH-002（認証失敗）
     *         HTTP 500 + MSG-SYSTEM-ERROR（RDS エラー等）
     */
    @GetMapping("/assignments")
    public ResponseEntity<?> listAssignments(
            @AuthenticationPrincipal String courierUserId) {
        if (courierUserId == null || courierUserId.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(createErrorResponse("MSG-AUTH-002", "ログインしてください。"));
        }

        try {
            List<DeliveryAssignmentSummary> assignments = deliveryService.listAssignments(courierUserId);
            return ResponseEntity.ok(assignments);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(createErrorResponse("MSG-SYSTEM-ERROR", "システムエラーが発生しました。"));
        }
    }

    /**
     * POST /api/delivery-app/accept/{orderId} - 配達受諾。
     * 配達者が配達依頼を受諾し、orders と delivery_candidates を更新。
     *
     * @param courierUserId      配達者ユーザーID（JWT から抽出）
     * @param orderId            注文ID（パスパラメータ）
     * @param selectionRequestId 選定要求ID（クエリパラメータ）
     * @return HTTP 200 + MSG-DELIVERY-003 + 受諾詳細
     *         HTTP 400 + MSG-ORDER-001（パス形式エラー）
     *         HTTP 401 + MSG-AUTH-002（認証失敗）
     *         HTTP 403 + MSG-AUTH-003（認可エラー：割り当てられていない）
     *         HTTP 409 + MSG-DELIVERY-002（重複受諾）
     *         HTTP 409 + MSG-ORDER-005（状態不正）
     *         HTTP 500 + MSG-SYSTEM-ERROR（サーバエラー）
     */
    @PostMapping("/accept/{orderId}")
    public ResponseEntity<Map<String, Object>> acceptDelivery(
            @AuthenticationPrincipal String courierUserId,
            @PathVariable String orderId,
            @RequestParam String selectionRequestId) {
        // 認証チェック
        if (courierUserId == null || courierUserId.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(createErrorResponse("MSG-AUTH-002", "ログインしてください。"));
        }

        // パラメータバリデーション
        if (orderId == null || orderId.isBlank() || selectionRequestId == null || selectionRequestId.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(createErrorResponse("MSG-ORDER-001", "入力内容を確認してください。"));
        }

        try {
            ActionResult result = deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId);
            return ResponseEntity.ok(createActionResponse(result));
        } catch (DeliveryOperationException e) {
            return ResponseEntity.status(e.getHttpStatus())
                .body(createErrorResponse(e.getMessageId(), e.getMessage()));
        } catch (Exception e) {
            // エラーハンドリング：DeliveryOperationException または その他
            String message = e.getMessage() != null ? e.getMessage() : "システムエラーが発生しました。";
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(createErrorResponse("MSG-SYSTEM-ERROR", message));
        }
    }

    /**
     * POST /api/delivery-app/start-delivery/{orderId} - 配達開始。
     */
    @PostMapping("/start-delivery/{orderId}")
    public ResponseEntity<Map<String, Object>> startDelivery(
            @AuthenticationPrincipal String courierUserId,
            @PathVariable String orderId) {
        if (courierUserId == null || courierUserId.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(createErrorResponse("MSG-AUTH-002", "ログインしてください。"));
        }

        if (orderId == null || orderId.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(createErrorResponse("MSG-ORDER-001", "入力内容を確認してください。"));
        }

        try {
            ActionResult result = deliveryService.startDelivery(courierUserId, orderId);
            return ResponseEntity.ok(createActionResponse(result));
        } catch (DeliveryOperationException e) {
            return ResponseEntity.status(e.getHttpStatus())
                .body(createErrorResponse(e.getMessageId(), e.getMessage()));
        } catch (Exception e) {
            String message = e.getMessage() != null ? e.getMessage() : "システムエラーが発生しました。";
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(createErrorResponse("MSG-SYSTEM-ERROR", message));
        }
    }

    /**
     * POST /api/delivery-app/delivery-complete/{orderId} - 配達完了。
     */
    @PostMapping("/delivery-complete/{orderId}")
    public ResponseEntity<Map<String, Object>> completeDelivery(
            @AuthenticationPrincipal String courierUserId,
            @PathVariable String orderId) {
        if (courierUserId == null || courierUserId.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(createErrorResponse("MSG-AUTH-002", "ログインしてください。"));
        }

        if (orderId == null || orderId.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(createErrorResponse("MSG-ORDER-001", "入力内容を確認してください。"));
        }

        try {
            ActionResult result = deliveryService.completeDelivery(courierUserId, orderId);
            return ResponseEntity.ok(createActionResponse(result));
        } catch (DeliveryOperationException e) {
            return ResponseEntity.status(e.getHttpStatus())
                .body(createErrorResponse(e.getMessageId(), e.getMessage()));
        } catch (Exception e) {
            String message = e.getMessage() != null ? e.getMessage() : "システムエラーが発生しました。";
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(createErrorResponse("MSG-SYSTEM-ERROR", message));
        }
    }

    private Map<String, Object> createActionResponse(ActionResult result) {
        Map<String, Object> response = new HashMap<>();
        response.put("messageId", result.messageId());
        response.put("orderId", result.orderId());
        response.put("status", result.status());
        response.put("selectedCourierUserId", result.selectedCourierUserId());
        response.put("selectionCompletedAt", result.selectionCompletedAt());
        return response;
    }

    /**
     * エラーレスポンス用マップ生成。
     */
    private Map<String, Object> createErrorResponse(String messageId, String errorMessage) {
        Map<String, Object> response = new HashMap<>();
        response.put("messageId", messageId);
        response.put("message", errorMessage);
        return response;
    }
}
