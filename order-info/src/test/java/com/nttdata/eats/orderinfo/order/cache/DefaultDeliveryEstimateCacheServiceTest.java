package com.nttdata.eats.orderinfo.order.cache;

import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryResponse;
import com.nttdata.eats.orderinfo.sagemaker.DeliveryEstimateInferenceRequest;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

/**
 * DefaultDeliveryEstimateCacheService 単体テスト。
 */
class DefaultDeliveryEstimateCacheServiceTest {

    private DefaultDeliveryEstimateCacheService service;
    private MutableClock clock;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-08-10T12:04:59Z"));
        service = new DefaultDeliveryEstimateCacheService(clock);
    }

    /**
     * TC-101: キャッシュキー生成
     */
    @Test
    void testGenerateCacheKey_Format() {
        // Arrange & Act
        String key = service.generateCacheKey(inferenceRequest("order-001", 3));

        // Assert
        assertNotNull(key);
        assertTrue(key.matches("delivery-estimate:[0-9a-f]{64}"));
        assertFalse(key.contains("rest-001"));
        assertFalse(key.contains("35.662"));
        ReflectionTestUtils.setField(service, "endpointName", "another-endpoint");
        assertNotEquals(key, service.generateCacheKey(inferenceRequest("order-001", 3)));
    }

    /**
     * TC-102: キャッシュセット・ゲット
     */
    @Test
    void testSetAndGet_Success() {
        // Arrange
        String key = service.generateCacheKey(inferenceRequest("order-001", 3));
        EstimateDeliveryResponse response = new EstimateDeliveryResponse(32, false, null);

        // Act
        service.set(key, response);
        Optional<EstimateDeliveryResponse> cached = service.get(key);

        // Assert
        assertTrue(cached.isPresent());
        assertEquals(32, cached.get().estimatedDeliveryMinutes());
        assertFalse(cached.get().fallbackUsed());
    }

    /**
     * TC-103: キャッシュミス
     */
    @Test
    void testGet_CacheMiss() {
        // Arrange & Act
        Optional<EstimateDeliveryResponse> cached = service.get("non-existent-key");

        // Assert
        assertTrue(cached.isEmpty());
    }

    /** TC-104: 特徴量差と5分タイムバケット境界でキーが異なる。 */
    @Test
    void testGenerateCacheKey_DifferentTimeBucket() {
        String key1 = service.generateCacheKey(inferenceRequest("order-001", 3));
        String sameFeaturesDifferentOrderId = service.generateCacheKey(inferenceRequest("order-002", 3));
        String differentQuantity = service.generateCacheKey(inferenceRequest("order-001", 4));
        DeliveryEstimateInferenceRequest differentStoreFeature = inferenceRequest(
            "order-001", 3, "yoshoku");
        DeliveryEstimateInferenceRequest differentHour = new DeliveryEstimateInferenceRequest(
            "order-001",
            "2026-08-10 13:00:00",
            "rest-001",
            35.662,
            139.704,
            "credit_card",
            100.0,
            3,
            new BigDecimal("2000.00"),
            1,
            0,
            "android",
            1,
            35.658,
            139.702,
            "washoku",
            "sushi",
            10,
            0,
            "shibuya");

        assertEquals(key1, sameFeaturesDifferentOrderId, "order_idは予測値へ影響しない");
        assertNotEquals(key1, differentQuantity, "数量が異なる場合は別の予測として扱う");
        assertNotEquals(key1, service.generateCacheKey(differentStoreFeature),
            "RDS店舗特徴量が異なる場合は別の予測として扱う");
        assertNotEquals(key1, service.generateCacheKey(differentHour), "モデルの時間特徴量をキーへ含める");
        clock.advance(Duration.ofSeconds(2));
        assertNotEquals(key1, service.generateCacheKey(inferenceRequest("order-001", 3)),
            "5分バケット境界を越えると別キーになる");
    }

    /**
    * TC-105: TTL 期限切れでキャッシュが自動削除される
     */
    @Test
    void testGet_ExpiredCache_SimulatedTTL() {
        // Arrange
        String key = "test-key-with-expired-ttl";
        EstimateDeliveryResponse response = new EstimateDeliveryResponse(32, false, null);
        service.set(key, response);

        assertTrue(service.get(key).isPresent());
        clock.advance(Duration.ofMinutes(5).plusMillis(1));

        assertTrue(service.get(key).isEmpty());
    }

    private DeliveryEstimateInferenceRequest inferenceRequest(String orderId, int itemCount) {
        return inferenceRequest(orderId, itemCount, "washoku");
        }

        private DeliveryEstimateInferenceRequest inferenceRequest(
            String orderId, int itemCount, String mainCategory) {
        return new DeliveryEstimateInferenceRequest(
                orderId,
                "2026-08-10 12:00:00",
                "rest-001",
                35.662,
                139.704,
                "credit_card",
                100.0,
                itemCount,
                new BigDecimal("2000.00"),
                1,
                0,
                "android",
                1,
                35.658,
                139.702,
                mainCategory,
                "sushi",
                10,
                0,
                "shibuya");
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
