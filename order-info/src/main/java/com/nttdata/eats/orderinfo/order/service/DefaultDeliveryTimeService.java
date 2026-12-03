package com.nttdata.eats.orderinfo.order.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.orderinfo.order.cache.DeliveryEstimateCacheService;
import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryRequest;
import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryResponse;
import com.nttdata.eats.orderinfo.order.entity.ConsumerDeliveryProfileEntity;
import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import com.nttdata.eats.orderinfo.order.exception.DeliveryEstimateInputException;
import com.nttdata.eats.orderinfo.order.repository.ConsumerDeliveryProfileRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.sagemaker.DeliveryEstimateInferenceRequest;
import com.nttdata.eats.orderinfo.sagemaker.SageMakerClient;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * 配達時間予測サービス実装。
 * REQ-003: SageMaker エンドポイント呼び出しによる配達時間予測
 * - 推論入力の生成（店舗座標、配送先座標、注文品目、時刻情報）
 * - SageMaker Runtime invoke（VPCE 経由）
 * - タイムアウト/失敗時フォールバック（45分）
 * - CloudWatch Logs 記録（成功/失敗）
 * - 5分キャッシング
 */
@Service
public class DefaultDeliveryTimeService implements DeliveryTimeService {

    private static final Logger logger = LoggerFactory.getLogger(DefaultDeliveryTimeService.class);
    
    private static final int FALLBACK_DELIVERY_MINUTES = 45;
    private static final String LOG_DELIVERY_ESTIMATE_TIMEOUT = "DELIVERY_ESTIMATE_TIMEOUT";
    private static final String LOG_DELIVERY_ESTIMATE_FALLBACK = "DELIVERY_ESTIMATE_FALLBACK";

    private final SageMakerClient sageMakerClient;
    private final RestaurantRepository restaurantRepository;
    private final ConsumerDeliveryProfileRepository consumerDeliveryProfileRepository;
    private final DeliveryEstimateCacheService cacheService;
    private final DeliveryEstimateFeatureAssembler featureAssembler;
    private final ObjectMapper objectMapper;
    
    @Value("${SAGEMAKER_INVOKE_TIMEOUT_MS:5000}")
    private long invokeTimeoutMillis;

    public DefaultDeliveryTimeService(
            SageMakerClient sageMakerClient,
            RestaurantRepository restaurantRepository,
            ConsumerDeliveryProfileRepository consumerDeliveryProfileRepository,
            DeliveryEstimateCacheService cacheService,
            DeliveryEstimateFeatureAssembler featureAssembler) {
        this.sageMakerClient = sageMakerClient;
        this.restaurantRepository = restaurantRepository;
        this.consumerDeliveryProfileRepository = consumerDeliveryProfileRepository;
        this.cacheService = cacheService;
        this.featureAssembler = featureAssembler;
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public EstimateDeliveryResponse estimate(EstimateDeliveryRequest request) {
        String correlationId = getCorrelationId();
        String consumerUserId = getConsumerUserId();
        
        logger.info("Delivery estimate started: correlationId={}, consumerUserId={}, storeId={}",
                correlationId, consumerUserId, request.storeId());
        
        // 1. 入力検証
        if (request.storeId() == null || request.storeId().isEmpty()) {
            throw new DeliveryEstimateInputException("storeId は必須です。");
        }
        
        // 2. 既定配達先が存在するか確認
        ConsumerDeliveryProfileEntity profile = consumerDeliveryProfileRepository.findById(consumerUserId)
                .orElseThrow(() -> new DeliveryEstimateInputException("既定の配達先が見つかりません。"));
        if (profile.getDeliveryLat() == null || profile.getDeliveryLon() == null) {
            throw new DeliveryEstimateInputException("既定の配達先が不正です。");
        }
        
        // 3. 推論入力を生成
        DeliveryEstimateInferenceRequest inferenceRequest = generateSageMakerRequest(
                request, profile, correlationId, consumerUserId);
        String sageMakerPayload = serializeInferenceRequest(inferenceRequest);

        // 4. 予測結果へ影響する特徴量からキャッシュキーを生成
        String cacheKey = cacheService.generateCacheKey(inferenceRequest);
        var cachedResponse = cacheService.get(cacheKey);
        if (cachedResponse.isPresent()) {
            logger.info("Delivery estimate from cache: cacheKey={}, minutes={}",
                    cacheKey, cachedResponse.get().estimatedDeliveryMinutes());
            return cachedResponse.get();
        }
        
        // 5. SageMaker invoke
        int estimatedMinutes;
        try {
            estimatedMinutes = sageMakerClient.invokeEndpoint(sageMakerPayload);
            
            // 7. キャッシュに格納
            EstimateDeliveryResponse response = new EstimateDeliveryResponse(estimatedMinutes, false, null);
            cacheService.set(cacheKey, response);
            
            logger.info("Delivery estimate success: correlationId={}, consumerUserId={}, estimatedMinutes={}",
                    correlationId, consumerUserId, estimatedMinutes);
            return response;
        } catch (java.util.concurrent.TimeoutException e) {
            // SageMaker invoke タイムアウト（SDK apiCallTimeout / apiCallAttemptTimeout 経由で TimeoutException に変換済み）
            logger.warn("SageMaker invoke timeout: correlationId={}, timeoutMs={}", correlationId, invokeTimeoutMillis);
            logDeliveryEstimateEvent(correlationId, consumerUserId, LOG_DELIVERY_ESTIMATE_TIMEOUT, "Timeout");
            return new EstimateDeliveryResponse(FALLBACK_DELIVERY_MINUTES, true, null);
        } catch (Exception e) {
            // SageMaker invoke 失敗（SDK 例外・接続エラー等）
            logger.error("SageMaker invoke failed: correlationId={}, error={}", correlationId, e.getMessage(), e);
            logDeliveryEstimateEvent(correlationId, consumerUserId, LOG_DELIVERY_ESTIMATE_FALLBACK, e.getMessage());
            return new EstimateDeliveryResponse(FALLBACK_DELIVERY_MINUTES, true, null);
        }
    }

    /**
     * SageMaker invoke 用の推論入力ペイロードを生成する。
     * 入力データ: 配送元座標(store_lat/lon), 配送先座標(customer_lat/lon), 注文品目, 時刻情報, storeId, deviceType, isAppChannel, orderDateTime
     */
        private DeliveryEstimateInferenceRequest generateSageMakerRequest(
            EstimateDeliveryRequest request,
            ConsumerDeliveryProfileEntity profile,
            String correlationId,
            String consumerUserId) {
        RestaurantEntity restaurant = restaurantRepository.findById(request.storeId()).orElseThrow(
                () -> new DeliveryEstimateInputException(
                        "店舗情報が見つかりません: storeId=" + request.storeId()));
        if (!isRestaurantAvailableForEstimate(restaurant.getStatus())) {
            throw new DeliveryEstimateInputException(
                    "利用できない店舗です: storeId=" + request.storeId());
        }
        return featureAssembler.assemble(request, profile, restaurant, correlationId, consumerUserId);
    }

    private String serializeInferenceRequest(DeliveryEstimateInferenceRequest request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize SageMaker request", exception);
        }
    }

    private boolean isRestaurantAvailableForEstimate(String status) {
        return "ACTIVE".equals(status);
    }

    /**
     * CloudWatch Logs にイベントを記録する。
     * 本実装では SLF4J ロギング。本番環境では CloudWatch Logs へ直接出力。
     */
    private void logDeliveryEstimateEvent(String correlationId, String consumerUserId, String eventType, String details) {
        logger.warn("DeliveryEstimate event: eventType={}, correlationId={}, consumerUserId={}, details={}",
                eventType, correlationId, consumerUserId, details);
    }

    /**
     * SecurityContext から consumerUserId を取得する。
     * JWT は API Gateway で検証済み、Bearer token で principal が設定されている。
     */
    private String getConsumerUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof String) {
            return (String) auth.getPrincipal();
        }
        return "unknown-user";
    }

    /**
     * リクエストヘッダから相関IDを取得する。
     * TraceIdFilter で MDC に設定された correlationId を取得する。
     */
    private String getCorrelationId() {
        String correlationId = MDC.get("correlationId");
        return correlationId != null ? correlationId : java.util.UUID.randomUUID().toString();
    }
}
