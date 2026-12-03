package com.nttdata.eats.deliveryselection.selection.service;

import com.nttdata.eats.deliveryselection.selection.entity.DeliveryCandidateEntity;
import com.nttdata.eats.deliveryselection.selection.entity.CourierLocationEntity;
import com.nttdata.eats.deliveryselection.selection.entity.UserEntity;
import com.nttdata.eats.deliveryselection.selection.repository.CourierDeliveryStats;
import com.nttdata.eats.deliveryselection.selection.repository.CourierPendingCandidateStats;
import com.nttdata.eats.deliveryselection.selection.repository.CourierLocationRepository;
import com.nttdata.eats.deliveryselection.selection.repository.DeliveryCandidateRepository;
import com.nttdata.eats.deliveryselection.selection.repository.OrderRepository;
import com.nttdata.eats.deliveryselection.selection.repository.UserRepository;
import com.nttdata.eats.deliveryselection.sqs.DeliverySelectionMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 配達員選定サービス実装。
 * SQS FIFO から受信したリクエストをもとに delivery_candidates テーブルに候補を登録する。
 * REQ-010: BR-011 に基づく選定ロジック実装済み。
 */
@Service
public class DefaultDeliverySelectionService implements DeliverySelectionService {

    private static final Logger log = LoggerFactory.getLogger(DefaultDeliverySelectionService.class);

    /** 候補として返す最大人数。 */
    static final int MAX_CANDIDATES = 3;

    private final DeliveryCandidateRepository candidateRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final CourierLocationRepository courierLocationRepository;
    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${eats.delivery-selection.max-pickup-distance-km:10.0}")
    private double maxPickupDistanceKm = 10.0;

    @Value("${eats.delivery-selection.courier-speed-km-per-hour:20.0}")
    private double courierSpeedKmPerHour = 20.0;

    @Value("${eats.delivery-selection.max-concurrent-deliveries:3}")
    private int maxConcurrentDeliveries = 3;

    @Value("${eats.delivery-selection.max-pending-candidates:3}")
    private int maxPendingCandidates = 3;

    public DefaultDeliverySelectionService(
            DeliveryCandidateRepository candidateRepository,
            UserRepository userRepository,
            OrderRepository orderRepository,
            CourierLocationRepository courierLocationRepository,
            RedisTemplate<String, Object> redisTemplate) {
        this.candidateRepository = candidateRepository;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.courierLocationRepository = courierLocationRepository;
        this.redisTemplate = redisTemplate;
    }

    /**
     * {@inheritDoc}
     * BR-011 に基づき以下の順序で処理する。
    * 1. 稼働中の配達員と固定基準位置、負荷を一括取得
    * 2. 固定基準位置なし、集荷距離超過、進行中配達数上限の配達員を除外
    * 3. 距離、負荷、最終配達完了時刻、配達員IDの順で最大3人を選定
    * 4. 計算した距離と順位を delivery_candidates に保存
    * 5. 候補なしの場合は呼び出し元へ通知要否を返す
     */
    @Override
    @Transactional
    public SelectionResult processSelectionRequest(DeliverySelectionMessage message) {
        log.info("配達員選定開始: orderId={}, selectionRequestId={}",
                message.orderId(), message.selectionRequestId());

        if (candidateRepository.existsBySelectionRequestId(message.selectionRequestId())) {
            log.info("処理済み配達員選定要求を無視: orderId={}, selectionRequestId={}",
                message.orderId(), message.selectionRequestId());
            return SelectionResult.COMPLETED;
        }

        var order = orderRepository.findByOrderIdForUpdate(message.orderId());
        if (order.isEmpty() || !"DELIVERY_SELECTION_IN_PROGRESS".equals(order.get().getStatus())) {
            log.info("選定対象外の注文を無視: orderId={}, selectionRequestId={}, status={}",
                    message.orderId(), message.selectionRequestId(),
                    order.map(value -> value.getStatus()).orElse("NOT_FOUND"));
            return SelectionResult.COMPLETED;
        }

        List<SelectedCourier> selectedCouriers = selectAndLockCouriers(message);

        if (selectedCouriers.isEmpty()) {
            log.warn("配達員候補なし: orderId={}", message.orderId());
            return SelectionResult.NO_CANDIDATE;
        }

        List<DeliveryCandidateEntity> entities = new ArrayList<>();
        int rank = 1;
        for (SelectedCourier selectedCourier : selectedCouriers) {
            DeliveryCandidateEntity entity = new DeliveryCandidateEntity();
            entity.setOrderId(message.orderId());
            entity.setSelectionRequestId(message.selectionRequestId());
            entity.setCourierUserId(selectedCourier.courierId());
            entity.setSelectionStatus("CANDIDATE");
            entity.setRank(rank++);
            entity.setCandidateDistanceKm(selectedCourier.distanceKm());
            entity.setEstimatedPickupTravelSeconds(selectedCourier.estimatedPickupTravelSeconds());
            entity.setEstimatedDeliveryTravelSeconds(selectedCourier.estimatedDeliveryTravelSeconds());
            entity.setCreatedAt(LocalDateTime.now());
            entity.setUpdatedAt(LocalDateTime.now());
            entities.add(entity);
        }
        candidateRepository.saveAll(entities);
        invalidateCourierCachesAfterCommit(selectedCouriers);
        log.info("配達員候補登録完了: orderId={}, 候補数={}", message.orderId(), entities.size());
        return SelectionResult.COMPLETED;
    }

    private void invalidateCourierCachesAfterCommit(List<SelectedCourier> selectedCouriers) {
        Runnable invalidate = () -> selectedCouriers.forEach(selectedCourier -> {
            String cacheKey = "delivery:courier:" + selectedCourier.courierId();
            try {
                redisTemplate.delete(cacheKey);
            } catch (RuntimeException ex) {
                log.warn("配達依頼一覧キャッシュの無効化に失敗: cacheKey={}", cacheKey, ex);
            }
        });
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            invalidate.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invalidate.run();
            }
        });
    }

    /**
     * BR-011 に基づく配達員選定ロジック。
     *
     * @param message SQS から受信した選定リクエスト
    * @return 選定された配達員と計算距離（選定順位順、最大3件）
     */
    private List<SelectedCourier> selectAndLockCouriers(DeliverySelectionMessage message) {
        List<UserEntity> activeCouriers;
        try {
            activeCouriers = userRepository.findByRoleAndIsActiveTrue("courier");
        } catch (DataAccessException ex) {
            log.error("配達員取得失敗。選定依頼を再試行: orderId={}, reason={}",
                    message.orderId(), ex.getMessage());
            throw new IllegalStateException("配達員取得に失敗しました。", ex);
        }
        log.info("稼働中配達員数: {}", activeCouriers.size());
        if (activeCouriers.isEmpty()) {
            return List.of();
        }

        List<String> courierIds = activeCouriers.stream().map(UserEntity::getUserId).toList();
        Map<String, CourierLocationEntity> locationsByCourierId = loadLocations(courierIds, message.orderId());
        Map<String, CourierDeliveryStats> statsByCourierId = loadDeliveryStats(courierIds, message.orderId());
        Map<String, Long> pendingCountsByCourierId = loadPendingCandidateCounts(courierIds, message.orderId());

        List<SelectedCourier> rankedCouriers = activeCouriers.stream()
            .map(courier -> toSelectedCourier(
                courier, locationsByCourierId, statsByCourierId, pendingCountsByCourierId, message))
            .filter(java.util.Objects::nonNull)
            .filter(candidate -> candidate.activeCount() < maxConcurrentDeliveries)
            .filter(candidate -> candidate.pendingCandidateCount() < maxPendingCandidates)
            .filter(candidate -> candidate.pickupDistanceKm() <= maxPickupDistanceKm)
            .sorted(Comparator.comparingDouble(SelectedCourier::pickupDistanceKm)
                .thenComparing(SelectedCourier::lastDeliveredAt,
                    Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(SelectedCourier::courierId))
            .toList();

        List<SelectedCourier> candidates = new ArrayList<>();
        boolean skippedLockedCourier = false;
        for (SelectedCourier courier : rankedCouriers) {
            if (candidates.size() == MAX_CANDIDATES) {
                break;
            }
            if (userRepository.findCourierByUserIdForUpdate(courier.courierId()).isEmpty()) {
                skippedLockedCourier = true;
                continue;
            }
            long activeCount = orderRepository.countActiveDeliveries(courier.courierId());
            long pendingCount = candidateRepository.countPendingCandidates(courier.courierId());
            if (activeCount < maxConcurrentDeliveries && pendingCount < maxPendingCandidates) {
                candidates.add(courier.withCurrentLoad(activeCount, pendingCount));
            }
        }

        if (candidates.isEmpty() && skippedLockedCourier) {
            throw new IllegalStateException("候補配達員が他の選定処理でロックされています。");
        }

        log.info("配達員候補選定完了: orderId={}, 候補数={}", message.orderId(), candidates.size());
        return candidates;
    }

    private Map<String, Long> loadPendingCandidateCounts(
            Collection<String> courierIds, String orderId) {
        try {
            Map<String, Long> result = new HashMap<>();
            candidateRepository.findPendingCandidateStats(courierIds)
                .forEach(stats -> result.put(stats.getCourierId(), stats.getPendingCount()));
            return result;
        } catch (DataAccessException ex) {
            log.error("未決候補数取得失敗。選定依頼を再試行: orderId={}, reason={}", orderId, ex.getMessage());
            throw new IllegalStateException("未決候補数の取得に失敗しました。", ex);
        }
    }

    private Map<String, CourierLocationEntity> loadLocations(
            Collection<String> courierIds, String orderId) {
        try {
            Map<String, CourierLocationEntity> result = new HashMap<>();
            courierLocationRepository.findByCourierUserIdIn(courierIds)
                    .forEach(location -> result.put(location.getCourierUserId(), location));
            return result;
        } catch (DataAccessException ex) {
            log.error("配達員位置取得失敗。選定依頼を再試行: orderId={}, reason={}", orderId, ex.getMessage());
            throw new IllegalStateException("配達員位置の取得に失敗しました。", ex);
        }
    }

    private Map<String, CourierDeliveryStats> loadDeliveryStats(
            Collection<String> courierIds, String orderId) {
        try {
            Map<String, CourierDeliveryStats> result = new HashMap<>();
            orderRepository.findDeliveryStats(courierIds)
                    .forEach(stats -> result.put(stats.getCourierId(), stats));
            return result;
        } catch (DataAccessException ex) {
            log.error("配達員負荷取得失敗。選定依頼を再試行: orderId={}, reason={}", orderId, ex.getMessage());
            throw new IllegalStateException("配達員負荷の取得に失敗しました。", ex);
        }
    }

    private SelectedCourier toSelectedCourier(
            UserEntity courier,
            Map<String, CourierLocationEntity> locationsByCourierId,
            Map<String, CourierDeliveryStats> statsByCourierId,
            Map<String, Long> pendingCountsByCourierId,
            DeliverySelectionMessage message) {
        CourierLocationEntity location = locationsByCourierId.get(courier.getUserId());
        if (location == null) {
            log.warn("固定基準位置がない配達員を除外: courierUserId={}", courier.getUserId());
            return null;
        }

        double pickupDistanceKm = DistanceCalculator.calculateKm(
                location.getLatitude(), location.getLongitude(),
            message.storeLat(), message.storeLon());
        double deliveryDistanceKm = DistanceCalculator.calculateKm(
            message.storeLat(), message.storeLon(),
            message.customerLat(), message.customerLon());
        BigDecimal distanceKm = DistanceCalculator.toPersistedDistance(
            pickupDistanceKm + deliveryDistanceKm);
        CourierDeliveryStats stats = statsByCourierId.get(courier.getUserId());
        long activeCount = stats == null ? 0 : stats.getActiveCount();
        long pendingCandidateCount = pendingCountsByCourierId.getOrDefault(courier.getUserId(), 0L);
        return new SelectedCourier(
                courier.getUserId(),
                pickupDistanceKm,
                distanceKm,
            DistanceCalculator.calculateTravelSeconds(pickupDistanceKm, courierSpeedKmPerHour),
            DistanceCalculator.calculateTravelSeconds(deliveryDistanceKm, courierSpeedKmPerHour),
                activeCount,
                pendingCandidateCount,
                stats == null ? null : stats.getLastDeliveredAt());
    }

    private record SelectedCourier(
            String courierId,
            double pickupDistanceKm,
            BigDecimal distanceKm,
            int estimatedPickupTravelSeconds,
            int estimatedDeliveryTravelSeconds,
            long activeCount,
            long pendingCandidateCount,
            LocalDateTime lastDeliveredAt) {

        private SelectedCourier withCurrentLoad(long currentActiveCount, long currentPendingCandidateCount) {
            return new SelectedCourier(
                courierId,
                pickupDistanceKm,
                distanceKm,
                estimatedPickupTravelSeconds,
                estimatedDeliveryTravelSeconds,
                currentActiveCount,
                currentPendingCandidateCount,
                lastDeliveredAt);
        }
    }
}
