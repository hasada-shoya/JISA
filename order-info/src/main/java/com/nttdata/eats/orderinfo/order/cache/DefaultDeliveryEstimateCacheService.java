package com.nttdata.eats.orderinfo.order.cache;

import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryResponse;
import com.nttdata.eats.orderinfo.sagemaker.DeliveryEstimateInferenceRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

/**
 * デフォルト配達時間予測キャッシュ実装。
 * ローカルメモリ上に TTL 5分でキャッシュ。
 * 本番環境では Redis（CACHE_ENDPOINT）への置き換え想定。
 */
@Service
public class DefaultDeliveryEstimateCacheService implements DeliveryEstimateCacheService {

    private static final Logger logger = LoggerFactory.getLogger(DefaultDeliveryEstimateCacheService.class);

    private static final long CACHE_TTL_MILLIS = 5 * 60 * 1000; // 5分
    private static final long TIME_BUCKET_MILLIS = 5 * 60 * 1000; // 5分単位でバケット
        private static final DateTimeFormatter ORDER_DATETIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Map<String, CacheEntry> localCache = new ConcurrentHashMap<>();
    private final Clock clock;

    public DefaultDeliveryEstimateCacheService() {
        this(Clock.systemUTC());
    }

    DefaultDeliveryEstimateCacheService(Clock clock) {
        this.clock = clock;
    }

    @Value("${eats.sagemaker.endpoint-name:${SAGEMAKER_ENDPOINT_NAME:unconfigured}}")
    private String endpointName = "unconfigured";

    @Autowired(required = false)
    private RedisTemplate<String, Object> redisTemplate;

    @Override
    public String generateCacheKey(DeliveryEstimateInferenceRequest request) {
        long timeBucket = clock.millis() / TIME_BUCKET_MILLIS;
        LocalDateTime orderDateTime = LocalDateTime.parse(
            request.orderDateTime(), ORDER_DATETIME_FORMATTER);
        String canonicalInput = String.join("|",
                endpointName,
                request.storeId(),
                String.valueOf(request.customerLat()),
                String.valueOf(request.customerLon()),
                String.valueOf(request.paymentMethod()),
                String.valueOf(request.deliveryFee()),
                String.valueOf(request.itemCount()),
                request.totalPrice().toPlainString(),
                String.valueOf(request.menuTypeHeavy()),
                String.valueOf(request.isFirstOrder()),
                request.deviceType(),
                String.valueOf(request.isAppChannel()),
                String.valueOf(request.storeLat()),
                String.valueOf(request.storeLon()),
                request.mainCategory(),
                request.storeCategory(),
                String.valueOf(request.storeAvgPrepTime()),
                String.valueOf(request.isChainStore()),
                request.areaCode(),
                String.valueOf(orderDateTime.getYear()),
                String.valueOf(orderDateTime.getMonthValue()),
                String.valueOf(orderDateTime.getDayOfMonth()),
                String.valueOf(orderDateTime.getHour()),
                String.valueOf(orderDateTime.getDayOfWeek().getValue() - 1),
                String.valueOf(timeBucket));
        return "delivery-estimate:" + sha256(canonicalInput);
    }

    @Override
    public Optional<EstimateDeliveryResponse> get(String key) {
        Optional<EstimateDeliveryResponse> redisCached = getFromRedis(key);
        if (redisCached.isPresent()) {
            return redisCached;
        }

        CacheEntry entry = localCache.get(key);
        if (entry == null) {
            return Optional.empty();
        }

        // TTL チェック
        if (clock.millis() - entry.createdAt > CACHE_TTL_MILLIS) {
            localCache.remove(key);
            return Optional.empty();
        }

        return Optional.of(entry.response);
    }

    @Override
    public void set(String key, EstimateDeliveryResponse value) {
        localCache.put(key, new CacheEntry(value, clock.millis()));

        if (redisTemplate == null) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key, value, 5, TimeUnit.MINUTES);
            logger.debug("Stored delivery estimate cache in Redis. key={}", key);
        } catch (RuntimeException ex) {
            logger.warn("Failed to set delivery estimate cache to Redis. key={}", key, ex);
        }
    }

    private Optional<EstimateDeliveryResponse> getFromRedis(String key) {
        if (redisTemplate == null) {
            return Optional.empty();
        }

        try {
            Object value = redisTemplate.opsForValue().get(key);
            if (value instanceof EstimateDeliveryResponse response) {
                logger.debug("Retrieved delivery estimate cache from Redis. key={}", key);
                return Optional.of(response);
            }
        } catch (RuntimeException ex) {
            logger.warn("Failed to get delivery estimate cache from Redis. key={}", key, ex);
        }
        return Optional.empty();
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    /**
     * キャッシュエントリ
     */
    private static class CacheEntry {
        final EstimateDeliveryResponse response;
        final long createdAt;

        CacheEntry(EstimateDeliveryResponse response, long createdAt) {
            this.response = response;
            this.createdAt = createdAt;
        }
    }
}
