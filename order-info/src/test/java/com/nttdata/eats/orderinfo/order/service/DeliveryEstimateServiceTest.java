package com.nttdata.eats.orderinfo.order.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.orderinfo.order.cache.DeliveryEstimateCacheService;
import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryRequest;
import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryResponse;
import com.nttdata.eats.orderinfo.order.entity.ConsumerDeliveryProfileEntity;
import com.nttdata.eats.orderinfo.order.entity.ProductEntity;
import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import com.nttdata.eats.orderinfo.order.exception.DeliveryEstimateInputException;
import com.nttdata.eats.orderinfo.order.repository.ConsumerDeliveryProfileRepository;
import com.nttdata.eats.orderinfo.order.repository.OrderRepository;
import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.sagemaker.DeliveryEstimateInferenceRequest;
import com.nttdata.eats.orderinfo.sagemaker.SageMakerClient;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * DeliveryTimeService 単体テスト。
 * テスト対象: DefaultDeliveryTimeService
 */
@ExtendWith(MockitoExtension.class)
class DeliveryEstimateServiceTest {

    @Mock
    private SageMakerClient sageMakerClient;

    @Mock
    private RestaurantRepository restaurantRepository;

    @Mock
    private ConsumerDeliveryProfileRepository consumerDeliveryProfileRepository;

    @Mock
    private DeliveryEstimateCacheService cacheService;

        @Mock
        private ProductRepository productRepository;

        @Mock
        private OrderRepository orderRepository;

    private DefaultDeliveryTimeService service;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        DeliveryEstimateFeatureAssembler featureAssembler = new DeliveryEstimateFeatureAssembler(
                productRepository, orderRepository);
        service = new DefaultDeliveryTimeService(
                sageMakerClient,
                restaurantRepository,
                consumerDeliveryProfileRepository,
                cacheService,
                featureAssembler);
        ReflectionTestUtils.setField(service, "invokeTimeoutMillis", 5000L);
        
        objectMapper = new ObjectMapper();
        
        // SecurityContext を初期化
        UsernamePasswordAuthenticationToken authentication = 
                new UsernamePasswordAuthenticationToken("user-001", null);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        lenient().when(productRepository.findAllById(any())).thenReturn(List.of(
                product("prod-001", "rest-001", "500.00", 0),
                product("prod-002", "rest-001", "750.00", 1)));
        lenient().when(orderRepository.existsByConsumerUserId("user-001")).thenReturn(false);
    }

    /**
     * TC-001: 正常系 - SageMaker invoke 成功
     */
    @Test
        void testEstimate_Success() throws Exception {
        // Arrange
        String storeId = "rest-001";
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
                storeId,
                List.of(
                        new EstimateDeliveryRequest.ItemRequest("prod-001", 1),
                        new EstimateDeliveryRequest.ItemRequest("prod-002", 2)
                ),
                "credit_card",
                "android",
                true,
                100.0,
                LocalDateTime.of(2026, 7, 31, 12, 0, 0)
        );

        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId(storeId);
        restaurant.setStoreLat(35.6580);
        restaurant.setStoreLon(139.7016);
        restaurant.setStatus("ACTIVE");
        restaurant.setMainCategory("SUSHI");
        restaurant.setStoreCategory("PREMIUM");
        restaurant.setIsChainStore(0);
        restaurant.setAreaCode("13101");
        restaurant.setStoreAvgPrepTime(10);

        ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
        profile.setUserId("user-001");
        profile.setDeliveryLat(35.6620);
        profile.setDeliveryLon(139.7040);

        when(consumerDeliveryProfileRepository.findById(anyString()))
                .thenReturn(Optional.of(profile));
        when(restaurantRepository.findById(storeId))
                .thenReturn(Optional.of(restaurant));
        when(cacheService.generateCacheKey(any(DeliveryEstimateInferenceRequest.class)))
                .thenReturn("cache-key-001");
        when(cacheService.get("cache-key-001")).thenReturn(Optional.empty());
        when(sageMakerClient.invokeEndpoint(anyString()))
                .thenReturn(32);

        // Act
        EstimateDeliveryResponse response = service.estimate(request);

        // Assert
        assertNotNull(response);
        assertEquals(32, response.estimatedDeliveryMinutes());
        assertFalse(response.fallbackUsed());
        assertNull(response.messageId());

        verify(cacheService, times(1)).set("cache-key-001", response);
        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(sageMakerClient, times(1)).invokeEndpoint(payloadCaptor.capture());

        String payload = payloadCaptor.getValue();
        assertNotNull(payload);

        var payloadJson = objectMapper.readTree(payload);
        assertEquals(storeId, payloadJson.get("store_id").asText());
        assertEquals("2026-07-31 12:00:00", payloadJson.get("order_datetime").asText());
        assertTrue(payloadJson.has("order_id"));
        assertTrue(payloadJson.has("customer_lat"));
        assertEquals(3, payloadJson.get("item_count").asInt());
        assertEquals(2000.0, payloadJson.get("total_price").asDouble());
        assertEquals("credit_card", payloadJson.get("payment_method").asText());
        assertEquals(1, payloadJson.get("menu_type_heavy").asInt());
        assertEquals(1, payloadJson.get("is_first_order").asInt());
        assertEquals("android", payloadJson.get("device_type").asText());
        assertEquals(1, payloadJson.get("is_app_channel").asInt());
        assertEquals(35.6580, payloadJson.get("store_lat").asDouble());
        assertEquals(139.7016, payloadJson.get("store_lon").asDouble());
        assertEquals("SUSHI", payloadJson.get("main_category").asText());
        assertEquals("PREMIUM", payloadJson.get("store_category").asText());
        assertEquals(10, payloadJson.get("store_avg_prep_time").asInt());
        assertEquals(0, payloadJson.get("is_chain_store").asInt());
        assertEquals("13101", payloadJson.get("area_code").asText());
        assertFalse(payloadJson.has("delivery_time_min"));
        assertEquals(Set.of(
                        "order_id", "order_datetime", "store_id", "customer_lat", "customer_lon",
                        "payment_method", "delivery_fee", "item_count", "total_price",
                        "menu_type_heavy", "is_first_order", "device_type", "is_app_channel",
                        "store_lat", "store_lon", "main_category", "store_category",
                        "store_avg_prep_time", "is_chain_store", "area_code"),
                objectMapper.convertValue(payloadJson, java.util.Map.class).keySet());
    }

    /**
     * TC-002: 正常系 - キャッシュヒット
     */
    @Test
    void testEstimate_CacheHit() throws java.util.concurrent.TimeoutException {
        // Arrange
        String storeId = "rest-001";
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
                storeId,
                List.of(new EstimateDeliveryRequest.ItemRequest("prod-001", 1)),
                "pc",
                false,
                null,
                null
        );

        ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
        profile.setUserId("user-001");
        profile.setDeliveryLat(35.6620);
        profile.setDeliveryLon(139.7040);

        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId(storeId);
        restaurant.setStoreLat(35.6580);
        restaurant.setStoreLon(139.7016);
        restaurant.setStatus("ACTIVE");
        restaurant.setMainCategory("washoku");
        restaurant.setStoreCategory("sushi");
        restaurant.setStoreAvgPrepTime(10);
        restaurant.setIsChainStore(0);
        restaurant.setAreaCode("shibuya");

        EstimateDeliveryResponse cachedResponse = new EstimateDeliveryResponse(28, false, null);

        when(consumerDeliveryProfileRepository.findById("user-001"))
                .thenReturn(Optional.of(profile));
        when(restaurantRepository.findById(storeId)).thenReturn(Optional.of(restaurant));
        when(cacheService.generateCacheKey(any(DeliveryEstimateInferenceRequest.class)))
                .thenReturn("cache-key-001");
        when(cacheService.get("cache-key-001"))
                .thenReturn(Optional.of(cachedResponse));

        // Act
        EstimateDeliveryResponse response = service.estimate(request);

        // Assert
        assertNotNull(response);
        assertEquals(28, response.estimatedDeliveryMinutes());
        assertFalse(response.fallbackUsed());
        
        // キャッシュヒット時は SageMaker invoke は呼ばれない
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    /**
     * TC-003: 異常系 - storeId が空
     */
    @Test
    void testEstimate_EmptyStoreId() throws java.util.concurrent.TimeoutException {
        // Arrange
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
                "",
                List.of(new EstimateDeliveryRequest.ItemRequest("prod-001", 1)),
                "pc",
                false,
                null,
                null
        );

                // Act & Assert
                assertThrows(DeliveryEstimateInputException.class, () -> service.estimate(request));

        // SageMaker invoke は呼ばれない
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    /**
     * TC-004: 異常系 - 既定配達先が未登録
     */
    @Test
    void testEstimate_NoDeliveryProfile() throws java.util.concurrent.TimeoutException {
        // Arrange
        String storeId = "rest-001";
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
                storeId,
                List.of(new EstimateDeliveryRequest.ItemRequest("prod-001", 1)),
                "pc",
                false,
                null,
                null
        );

        when(consumerDeliveryProfileRepository.findById("user-001"))
                .thenReturn(Optional.empty());

                // Act & Assert
                assertThrows(DeliveryEstimateInputException.class, () -> service.estimate(request));

        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    /**
     * TC-005: 異常系 - SageMaker invoke タイムアウト
     */
    @Test
    void testEstimate_SageMakerTimeout() throws java.util.concurrent.TimeoutException {
        // Arrange
        String storeId = "rest-001";
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
                storeId,
                List.of(new EstimateDeliveryRequest.ItemRequest("prod-001", 1)),
                "pc",
                false,
                null,
                null
        );

        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId(storeId);
        restaurant.setStoreLat(35.6580);
        restaurant.setStoreLon(139.7016);
        restaurant.setStatus("ACTIVE");
        restaurant.setMainCategory("SUSHI");
        restaurant.setStoreCategory("PREMIUM");
        restaurant.setIsChainStore(0);
        restaurant.setAreaCode("13101");
        restaurant.setStoreAvgPrepTime(10);

        ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
        profile.setUserId("user-001");
        profile.setDeliveryLat(35.6620);
        profile.setDeliveryLon(139.7040);

        when(consumerDeliveryProfileRepository.findById(anyString()))
                .thenReturn(Optional.of(profile));
        when(restaurantRepository.findById(storeId))
                .thenReturn(Optional.of(restaurant));
        
        // doThrow を使用して TimeoutException をスロー（SageMakerClient インターフェースの throws 契約に従う）
        doThrow(new java.util.concurrent.TimeoutException("SageMaker invoke timeout"))
                .when(sageMakerClient).invokeEndpoint(anyString());
        ListAppender<ILoggingEvent> logAppender = attachLogAppender();

        // Act
        EstimateDeliveryResponse response = service.estimate(request);

        // Assert
        assertNotNull(response);
        assertEquals(45, response.estimatedDeliveryMinutes());
        assertTrue(response.fallbackUsed());
        assertNull(response.messageId());
        assertTrue(logAppender.list.stream().anyMatch(event ->
                event.getFormattedMessage().contains("eventType=DELIVERY_ESTIMATE_TIMEOUT")));
    }

    /**
     * TC-006: 異常系 - SageMaker invoke 失敗（SDK 例外）
     */
    @Test
    void testEstimate_SageMakerFailure() throws java.util.concurrent.TimeoutException {
        // Arrange
        String storeId = "rest-001";
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
                storeId,
                List.of(new EstimateDeliveryRequest.ItemRequest("prod-001", 1)),
                "pc",
                false,
                null,
                null
        );

        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId(storeId);
        restaurant.setStoreLat(35.6580);
        restaurant.setStoreLon(139.7016);
        restaurant.setStatus("ACTIVE");
        restaurant.setMainCategory("SUSHI");
        restaurant.setStoreCategory("PREMIUM");
        restaurant.setIsChainStore(0);
        restaurant.setAreaCode("13101");
        restaurant.setStoreAvgPrepTime(10);

        ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
        profile.setUserId("user-001");
        profile.setDeliveryLat(35.6620);
        profile.setDeliveryLon(139.7040);

        when(cacheService.generateCacheKey(any(DeliveryEstimateInferenceRequest.class)))
                .thenReturn("cache-key-001");
        when(cacheService.get("cache-key-001")).thenReturn(Optional.empty());
        when(consumerDeliveryProfileRepository.findById(anyString()))
                .thenReturn(Optional.of(profile));
        when(restaurantRepository.findById(storeId))
                .thenReturn(Optional.of(restaurant));
        
        doThrow(new RuntimeException("SageMaker 5xx error"))
                .when(sageMakerClient).invokeEndpoint(anyString());
        ListAppender<ILoggingEvent> logAppender = attachLogAppender();

        // Act
        EstimateDeliveryResponse response = service.estimate(request);

        // Assert
        assertNotNull(response);
        assertEquals(45, response.estimatedDeliveryMinutes());
        assertTrue(response.fallbackUsed());
        assertNull(response.messageId());
        assertTrue(logAppender.list.stream().anyMatch(event ->
                event.getFormattedMessage().contains("eventType=DELIVERY_ESTIMATE_FALLBACK")));
    }

    /**
     * TC-007: 異常系 - 店舗が ACTIVE でない
     */
    @Test
    void testEstimate_RestaurantNotActive() throws java.util.concurrent.TimeoutException {
        // Arrange
        String storeId = "rest-001";
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
                storeId,
                List.of(new EstimateDeliveryRequest.ItemRequest("prod-001", 1)),
                "pc",
                false,
                null,
                null
        );

        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId(storeId);
        restaurant.setStatus("CLOSED");

        ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
        profile.setUserId("user-001");
        profile.setDeliveryLat(35.6620);
        profile.setDeliveryLon(139.7040);

        when(consumerDeliveryProfileRepository.findById(anyString()))
                .thenReturn(Optional.of(profile));
        when(restaurantRepository.findById(storeId))
                .thenReturn(Optional.of(restaurant));

        assertThrows(DeliveryEstimateInputException.class, () -> service.estimate(request));
        
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    @Test
        void testEstimate_ProductNotFound() throws java.util.concurrent.TimeoutException {
        when(consumerDeliveryProfileRepository.findById("user-001"))
                .thenReturn(Optional.of(validProfile()));
        when(restaurantRepository.findById("rest-001"))
                .thenReturn(Optional.of(activeRestaurant()));
        when(productRepository.findAllById(any())).thenReturn(List.of());

        assertThrows(DeliveryEstimateInputException.class, () -> service.estimate(validRequest()));
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    @Test
        void testEstimate_ProductBelongsToDifferentRestaurant() throws java.util.concurrent.TimeoutException {
        when(consumerDeliveryProfileRepository.findById("user-001"))
                .thenReturn(Optional.of(validProfile()));
        when(restaurantRepository.findById("rest-001"))
                .thenReturn(Optional.of(activeRestaurant()));
        when(productRepository.findAllById(any()))
                .thenReturn(List.of(product("prod-001", "rest-002", "500.00", 0)));

        assertThrows(DeliveryEstimateInputException.class, () -> service.estimate(validRequest()));
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    @Test
        void testEstimate_RestaurantNotFound() throws java.util.concurrent.TimeoutException {
        when(consumerDeliveryProfileRepository.findById("user-001"))
                .thenReturn(Optional.of(validProfile()));
        when(restaurantRepository.findById("rest-001")).thenReturn(Optional.empty());

        assertThrows(DeliveryEstimateInputException.class, () -> service.estimate(validRequest()));
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    @Test
        void testEstimate_ProfileRepositoryFailure() throws java.util.concurrent.TimeoutException {
        when(consumerDeliveryProfileRepository.findById("user-001"))
                .thenThrow(new RuntimeException("database unavailable"));

        assertThrows(RuntimeException.class, () -> service.estimate(validRequest()));
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    @Test
        void testEstimate_RestaurantRepositoryFailure() throws java.util.concurrent.TimeoutException {
        when(consumerDeliveryProfileRepository.findById("user-001"))
                .thenReturn(Optional.of(validProfile()));
        when(restaurantRepository.findById("rest-001"))
                .thenThrow(new RuntimeException("database unavailable"));

        assertThrows(RuntimeException.class, () -> service.estimate(validRequest()));
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    @Test
        void testEstimate_ProductRepositoryFailure() throws java.util.concurrent.TimeoutException {
        when(consumerDeliveryProfileRepository.findById("user-001"))
                .thenReturn(Optional.of(validProfile()));
        when(restaurantRepository.findById("rest-001"))
                .thenReturn(Optional.of(activeRestaurant()));
        when(productRepository.findAllById(any()))
                .thenThrow(new RuntimeException("database unavailable"));

        assertThrows(RuntimeException.class, () -> service.estimate(validRequest()));
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    @Test
        void testEstimate_OrderRepositoryFailure() throws java.util.concurrent.TimeoutException {
        when(consumerDeliveryProfileRepository.findById("user-001"))
                .thenReturn(Optional.of(validProfile()));
        when(restaurantRepository.findById("rest-001"))
                .thenReturn(Optional.of(activeRestaurant()));
        when(orderRepository.existsByConsumerUserId("user-001"))
                .thenThrow(new RuntimeException("database unavailable"));

        assertThrows(RuntimeException.class, () -> service.estimate(validRequest()));
        verify(sageMakerClient, never()).invokeEndpoint(anyString());
    }

    private EstimateDeliveryRequest validRequest() {
        return new EstimateDeliveryRequest(
                "rest-001",
                List.of(new EstimateDeliveryRequest.ItemRequest("prod-001", 1)),
                "pc",
                false,
                null,
                null);
    }

    private ConsumerDeliveryProfileEntity validProfile() {
        ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
        profile.setUserId("user-001");
        profile.setDeliveryLat(35.6620);
        profile.setDeliveryLon(139.7040);
        return profile;
    }

    private RestaurantEntity activeRestaurant() {
        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId("rest-001");
        restaurant.setStatus("ACTIVE");
        return restaurant;
    }

        private ListAppender<ILoggingEvent> attachLogAppender() {
                Logger logger = (Logger) LoggerFactory.getLogger(DefaultDeliveryTimeService.class);
                ListAppender<ILoggingEvent> appender = new ListAppender<>();
                appender.start();
                logger.addAppender(appender);
                return appender;
        }

        private ProductEntity product(
                        String productId,
                        String restaurantId,
                        String unitPrice,
                        int menuTypeHeavy) {
                ProductEntity product = new ProductEntity();
                product.setProductId(productId);
                product.setRestaurantId(restaurantId);
                product.setUnitPrice(new BigDecimal(unitPrice));
                product.setMenuTypeHeavy(menuTypeHeavy);
                return product;
        }
}
