package com.nttdata.eats.deliveryapp.delivery.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.deliveryapp.common.api.DeliveryAuditLog;
import com.nttdata.eats.deliveryapp.delivery.dto.ActionResult;
import com.nttdata.eats.deliveryapp.delivery.dto.DeliveryAssignmentSummary;
import com.nttdata.eats.deliveryapp.delivery.entity.DeliveryCandidateEntity;
import com.nttdata.eats.deliveryapp.delivery.entity.OrderEntity;
import com.nttdata.eats.deliveryapp.delivery.exception.DeliveryOperationException;
import com.nttdata.eats.deliveryapp.delivery.repository.DeliveryCandidateRepository;
import com.nttdata.eats.deliveryapp.delivery.repository.OrderRepository;
import com.nttdata.eats.deliveryapp.delivery.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 配達サービス実装。
 * REQ-006: 配達依頼一覧取得（Redis キャッシュ）、配達受諾（悲観ロック、状態遷移）
 * - GET /api/delivery-app/assignments: listAssignments()
 * - POST /api/delivery-app/accept/{orderId}: acceptDelivery()
 */
@Service
public class DefaultDeliveryService implements DeliveryService {

    private final DeliveryCandidateRepository candidateRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final RedisTemplate<String, Object> redisTemplate;
    private final DeliveryAuditLog auditLog;
    private final ObjectMapper objectMapper;

    @Value("${eats.delivery.max-concurrent-deliveries:3}")
    private int maxConcurrentDeliveries = 3;

    @Autowired
    public DefaultDeliveryService(
            DeliveryCandidateRepository candidateRepository,
            OrderRepository orderRepository,
            UserRepository userRepository,
            RedisTemplate<String, Object> redisTemplate,
            DeliveryAuditLog auditLog) {
        this.candidateRepository = candidateRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.redisTemplate = redisTemplate;
        this.auditLog = auditLog;
        this.objectMapper = new ObjectMapper();
    }

    /**
     * {@inheritDoc}
     * 配達者に割り当てられた配達依頼一覧を取得。
     * Redis キャッシュ確認 → MISS の場合 RDS 問合せ → キャッシュ登録。
     * - キー: delivery:courier:{user_id}
     * - TTL: 60 秒
     * - キャッシュ値: JSON 形式の DeliveryAssignmentSummary 配列
     * - orderStatus 対応版：Repository が orderStatus を SELECT に含める
     *
     * @param courierUserId 配達者ユーザーID
     * @return 配達依頼一覧（最大 100 件）
     */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public List<DeliveryAssignmentSummary> listAssignments(String courierUserId) {
        String cacheKey = "delivery:courier:" + courierUserId;

        // 1. Redis キャッシュ確認（接続失敗時は RDS 問合せへフォールバック）
        Object cachedValue = null;
        try {
            cachedValue = redisTemplate.opsForValue().get(cacheKey);
        } catch (Exception e) {
            // Redis 接続失敗時はキャッシュをスキップして RDS へ進む
        }
        if (cachedValue != null) {
            try {
                String json = cachedValue instanceof String s ? s : objectMapper.writeValueAsString(cachedValue);
                List<DeliveryAssignmentSummary> cachedAssignments =
                    objectMapper.readValue(
                        json,
                        objectMapper.getTypeFactory().constructCollectionType(
                            List.class, DeliveryAssignmentSummary.class
                        )
                    );
                List<DeliveryAssignmentSummary> assignmentsWithCapacity = addCapacity(cachedAssignments);
                auditLog.logGetAssignments(courierUserId, assignmentsWithCapacity.size(), true);
                return assignmentsWithCapacity;
            } catch (Exception e) {
                // キャッシュデシリアライズ失敗時は、RDS 問合せへ進行
            }
        }

        // 2. Redis MISS: RDS から配達依頼一覧を取得（orderStatus を含める）
        List<DeliveryAssignmentSummary> assignments = candidateRepository
            .findAssignmentsByCourierUserIdWithOrderStatus(courierUserId)
            .stream()
            .limit(100)
            .map(assignment -> assignment.withMaxConcurrentDeliveries(maxConcurrentDeliveries))
            .toList();

        // 3. Redis へキャッシュ登録（TTL 60 秒）
        try {
            String cacheValue = objectMapper.writeValueAsString(assignments);
            redisTemplate.opsForValue().set(cacheKey, cacheValue, 60, TimeUnit.SECONDS);
        } catch (Exception e) {
            // キャッシュ登録失敗時は、ログ出力のみ（RDS 結果は返却）
            auditLog.logGetAssignments(courierUserId, assignments.size(), false);
        }

        auditLog.logGetAssignments(courierUserId, assignments.size(), false);
        return assignments;
    }

    private List<DeliveryAssignmentSummary> addCapacity(List<DeliveryAssignmentSummary> assignments) {
        return assignments.stream()
            .map(assignment -> assignment.withMaxConcurrentDeliveries(maxConcurrentDeliveries))
            .toList();
    }

    /**
     * {@inheritDoc}
     * 配達依頼を受諾し、delivery_candidates と orders を更新。
    * - トランザクション: 開始 → orders FOR UPDATE ロック → delivery_candidates FOR UPDATE ロック → 状態遷移 → コミット
     * - ロック待機: 3 秒タイムアウト
     * - 分離レベル: READ COMMITTED
     * - 重複受諾防止: selection_status = CANDIDATE のみ受諾可能
     * - キャッシュ無効化: Redis から delivery:courier:{user_id} を削除
     *
     * @param courierUserId       配達者ユーザーID
     * @param orderId             注文ID
     * @param selectionRequestId  選定要求ID
     * @return 受諾結果（orderId, status=DELIVERY_ASSIGNED, selectedCourierUserId, selectionCompletedAt）
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ActionResult acceptDelivery(String courierUserId, String orderId, String selectionRequestId) {
        // 1. orders を FOR UPDATE でロック取得
        OrderEntity order = orderRepository.findByOrderIdForUpdate(orderId)
            .orElseThrow(() -> new DeliveryOperationException(
                DeliveryOperationException.ErrorType.INVALID_STATUS_TRANSITION,
                "MSG-SYSTEM-ERROR",
                "システムエラーが発生しました。",
                HttpStatus.INTERNAL_SERVER_ERROR));

        // 2. orders の status が DELIVERY_SELECTION_IN_PROGRESS であることを確認
        if (!"DELIVERY_SELECTION_IN_PROGRESS".equals(order.getStatus())) {
            throw new DeliveryOperationException(
                DeliveryOperationException.ErrorType.INVALID_STATUS_TRANSITION,
                "MSG-ORDER-005",
                "現在の状態ではこの操作を実行できません。",
                HttpStatus.CONFLICT);
        }

        // 3. delivery_candidates を FOR UPDATE でロック取得
        DeliveryCandidateEntity candidate = candidateRepository
            .findForUpdateByOrderIdAndSelectionRequestAndCourier(orderId, selectionRequestId, courierUserId)
            .orElseThrow(() -> {
                auditLog.logAuthorizationFailure("ACCEPT", orderId, courierUserId, null);
                return new DeliveryOperationException(
                    DeliveryOperationException.ErrorType.ORDER_NOT_FOUND,
                    "MSG-AUTH-003",
                    "この操作を実行する権限がありません。",
                    HttpStatus.FORBIDDEN);
            });

        // 4. 状態遷移バリデーション: CANDIDATE のみ受諾可能
        if (!"CANDIDATE".equals(candidate.getSelectionStatus())) {
            throw new DeliveryOperationException(
                DeliveryOperationException.ErrorType.DUPLICATE_ACCEPTANCE,
                "MSG-DELIVERY-002",
                "この配達依頼はすでに受諾されています。",
                HttpStatus.CONFLICT);
        }

        userRepository.findCourierByUserIdForUpdate(courierUserId)
            .orElseThrow(() -> new DeliveryOperationException(
                DeliveryOperationException.ErrorType.FORBIDDEN,
                "MSG-AUTH-003",
                "この操作を実行する権限がありません。",
                HttpStatus.FORBIDDEN));

        long activeDeliveryCount = orderRepository.countActiveDeliveries(courierUserId);
        if (activeDeliveryCount >= maxConcurrentDeliveries) {
            throw new DeliveryOperationException(
                DeliveryOperationException.ErrorType.COURIER_CAPACITY_EXCEEDED,
                "MSG-DELIVERY-006",
                "担当可能件数の上限（" + maxConcurrentDeliveries
                    + "件）に達しています。担当中の配達を完了してから再度お試しください。",
                HttpStatus.CONFLICT);
        }

        // 5. delivery_candidates.selection_status を CANDIDATE → ACCEPTED に更新
        LocalDateTime now = LocalDateTime.now();
        candidate.setSelectionStatus("ACCEPTED");
        candidate.setUpdatedAt(now);
        candidateRepository.save(candidate);

        // 6. orders を更新（status, selected_courier_user_id, selection_completed_at, updated_at）
        order.setStatus("DELIVERY_ASSIGNED");
        order.setSelectedCourierUserId(courierUserId);
        order.setSelectionCompletedAt(now);
        order.setUpdatedAt(now);
        orderRepository.save(order);

        // 7. Redis キャッシュ削除（失敗時も処理継続）
        String cacheKey = "delivery:courier:" + courierUserId;
        try {
            Boolean deleted = redisTemplate.delete(cacheKey);
            auditLog.logCacheInvalidation(courierUserId, deleted != null && deleted);
        } catch (Exception e) {
            auditLog.logCacheInvalidation(courierUserId, false);
        }

        // 8. CloudWatch Logs へイベント出力
        auditLog.logDeliveryAccepted(orderId, courierUserId, selectionRequestId, true);

        // 9. レスポンス作成
        Instant completedAt = now.atZone(ZoneId.of("UTC")).toInstant();
        return new ActionResult("MSG-DELIVERY-003", orderId, "DELIVERY_ASSIGNED", courierUserId, completedAt);
    }

    /**
     * {@inheritDoc}
     * 配達開始処理（COOKING_COMPLETED → OUT_FOR_DELIVERY）。
     * - orders.selected_courier_user_id が courierUserId と一致することを確認
     * - Redis キャッシュ無効化（失敗時も処理継続）
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ActionResult startDelivery(String courierUserId, String orderId) {
        OrderEntity order = orderRepository.findByOrderIdForUpdate(orderId)
            .orElseThrow(() -> new DeliveryOperationException(
                DeliveryOperationException.ErrorType.ORDER_NOT_FOUND,
                "MSG-ORDER-004",
                "注文が見つかりません。",
                HttpStatus.NOT_FOUND));

        String selectedCourier = order.getSelectedCourierUserId();
        if (selectedCourier == null || selectedCourier.isBlank() || !selectedCourier.equals(courierUserId)) {
            auditLog.logAuthorizationFailure("START_DELIVERY", orderId, courierUserId, selectedCourier);
            throw new DeliveryOperationException(
                DeliveryOperationException.ErrorType.FORBIDDEN,
                "MSG-AUTH-003",
                "この操作を実行する権限がありません。",
                HttpStatus.FORBIDDEN);
        }

        if (!"COOKING_COMPLETED".equals(order.getStatus())) {
            throw new DeliveryOperationException(
                DeliveryOperationException.ErrorType.INVALID_STATUS_TRANSITION,
                "MSG-ORDER-005",
                "現在の状態ではこの操作を実行できません。",
                HttpStatus.CONFLICT);
        }

        LocalDateTime now = LocalDateTime.now();
        order.setStatus("OUT_FOR_DELIVERY");
        order.setDeliveryStartedAt(now);
        order.setUpdatedAt(now);
        orderRepository.save(order);

        String cacheKey = "delivery:courier:" + courierUserId;
        try {
            redisTemplate.delete(cacheKey);
        } catch (Exception ignored) {
            // キャッシュ削除失敗時も処理継続
        }

        Instant ts = now.atZone(ZoneId.of("UTC")).toInstant();
        return new ActionResult("MSG-DELIVERY-004", orderId, "OUT_FOR_DELIVERY", courierUserId, ts);
    }

    /**
     * {@inheritDoc}
     * 配達完了処理（OUT_FOR_DELIVERY → DELIVERED）。
     * - orders.selected_courier_user_id が courierUserId と一致することを確認
     * - Redis キャッシュ無効化（失敗時も処理継続）
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ActionResult completeDelivery(String courierUserId, String orderId) {
        OrderEntity order = orderRepository.findByOrderIdForUpdate(orderId)
            .orElseThrow(() -> new DeliveryOperationException(
                DeliveryOperationException.ErrorType.ORDER_NOT_FOUND,
                "MSG-ORDER-004",
                "注文が見つかりません。",
                HttpStatus.NOT_FOUND));

        String selectedCourier = order.getSelectedCourierUserId();
        if (selectedCourier == null || selectedCourier.isBlank() || !selectedCourier.equals(courierUserId)) {
            auditLog.logAuthorizationFailure("COMPLETE_DELIVERY", orderId, courierUserId, selectedCourier);
            throw new DeliveryOperationException(
                DeliveryOperationException.ErrorType.FORBIDDEN,
                "MSG-AUTH-003",
                "この操作を実行する権限がありません。",
                HttpStatus.FORBIDDEN);
        }

        if (!"OUT_FOR_DELIVERY".equals(order.getStatus())) {
            throw new DeliveryOperationException(
                DeliveryOperationException.ErrorType.INVALID_STATUS_TRANSITION,
                "MSG-ORDER-005",
                "現在の状態ではこの操作を実行できません。",
                HttpStatus.CONFLICT);
        }

        LocalDateTime now = LocalDateTime.now();
        order.setStatus("DELIVERED");
        order.setDeliveredAt(now);
        if (order.getOrderDateTime() != null) {
            BigDecimal deliverySeconds = BigDecimal.valueOf(
                Duration.between(order.getOrderDateTime(), now).toSeconds());
            order.setDeliveryTimeMin(
                deliverySeconds.divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
        }
        order.setUpdatedAt(now);
        orderRepository.save(order);

        String cacheKey = "delivery:courier:" + courierUserId;
        try {
            redisTemplate.delete(cacheKey);
        } catch (Exception ignored) {
            // キャッシュ削除失敗時も処理継続
        }

        Instant ts = now.atZone(ZoneId.of("UTC")).toInstant();
        return new ActionResult("MSG-DELIVERY-005", orderId, "DELIVERED", courierUserId, ts);
    }

}
