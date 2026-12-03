package com.nttdata.eats.orderinfo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nttdata.eats.orderinfo.order.dto.CreateOrderRequest;
import com.nttdata.eats.orderinfo.order.dto.CreateOrderResponse;
import com.nttdata.eats.orderinfo.order.dto.OrderStatusResponse;
import com.nttdata.eats.orderinfo.order.dto.OrderSummaryResponse;
import com.nttdata.eats.orderinfo.order.entity.ConsumerDeliveryProfileEntity;
import com.nttdata.eats.orderinfo.order.entity.OrderEntity;
import com.nttdata.eats.orderinfo.order.entity.OrderItemEntity;
import com.nttdata.eats.orderinfo.order.exception.OrderAccessForbiddenException;
import com.nttdata.eats.orderinfo.order.exception.DuplicateSubmissionException;
import com.nttdata.eats.orderinfo.order.exception.IdempotencyKeyValidationException;
import com.nttdata.eats.orderinfo.order.exception.MultiStoreOrderException;
import com.nttdata.eats.orderinfo.order.exception.StockShortageException;
import com.nttdata.eats.orderinfo.order.exception.OrderNotFoundException;
import com.nttdata.eats.orderinfo.order.entity.ProductEntity;
import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import com.nttdata.eats.orderinfo.order.repository.OrderItemRepository;
import com.nttdata.eats.orderinfo.order.repository.OrderRepository;
import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.order.repository.ConsumerDeliveryProfileRepository;
import com.nttdata.eats.orderinfo.order.repository.UserRepository;
import com.nttdata.eats.orderinfo.sqs.DeliverySelectionQueueSender;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;

@ExtendWith(MockitoExtension.class)
class DefaultOrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private RestaurantRepository restaurantRepository;

    @Mock
    private ConsumerDeliveryProfileRepository consumerDeliveryProfileRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private com.nttdata.eats.orderinfo.order.repository.DeliveryCandidateRepository deliveryCandidateRepository;

    @Mock
    private DeliverySelectionQueueSender queueSender;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @InjectMocks
    private DefaultOrderService target;

    @Test
    @DisplayName("REQ-004: should_returnOrderStatusResponse_when_consumerOwnsOrder")
    void should_returnOrderStatusResponse_when_consumerOwnsOrder() {
        OrderEntity order = buildOrderEntity();
        when(orderRepository.findById("order-001")).thenReturn(Optional.of(order));

        OrderStatusResponse response = target.getOrderStatus("consumer-001", "order-001");

        assertThat(response.orderId()).isEqualTo("order-001");
        assertThat(response.status()).isEqualTo("OUT_FOR_DELIVERY");
        assertThat(response.restaurantId()).isEqualTo("restaurant-001");
        assertThat(response.cancelable()).isFalse();
        assertThat(response.selectedCourierUserId()).isEqualTo("courier-001");
        assertThat(response.cancellationMessageId()).isNull();
        assertThat(response.statusTimeline()).hasSize(6);
        assertThat(response.statusTimeline().getFirst().status()).isEqualTo("STORE_PENDING");
        assertThat(response.statusTimeline().getLast().status()).isEqualTo("OUT_FOR_DELIVERY");
    }

    @Test
    @DisplayName("REQ-004: should_returnCancelableTrue_when_statusIsStorePending")
    void should_returnCancelableTrue_when_statusIsStorePending() {
        OrderEntity order = buildOrderEntity();
        setField(order, "status", "STORE_PENDING");
        when(orderRepository.findById("order-001")).thenReturn(Optional.of(order));

        OrderStatusResponse response = target.getOrderStatus("consumer-001", "order-001");

        assertThat(response.cancelable()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "STORE_ACCEPTED",
        "DELIVERY_SELECTION_IN_PROGRESS",
        "DELIVERY_ASSIGNED",
        "COOKING_COMPLETED",
        "OUT_FOR_DELIVERY",
        "DELIVERED",
        "RECEIVED",
        "SYSTEM_CANCELLED",
        "USER_CANCELLED"
    })
    @DisplayName("REQ-004: should_returnCancelableFalse_when_statusIsNotStorePending")
    void should_returnCancelableFalse_when_statusIsNotStorePending(String status) {
        OrderEntity order = buildOrderEntity();
        setField(order, "status", status);
        when(orderRepository.findById("order-001")).thenReturn(Optional.of(order));

        OrderStatusResponse response = target.getOrderStatus("consumer-001", "order-001");

        assertThat(response.cancelable()).isFalse();
    }

    @Test
    @DisplayName("REQ-004: should_returnOrderStatusEnum_when_listingOrders")
    void should_returnOrderStatusEnum_when_listingOrders() {
        OrderEntity order = buildOrderEntity();
        when(orderRepository.findByConsumerUserIdOrderByCreatedAtDesc("consumer-001")).thenReturn(List.of(order));

        List<OrderSummaryResponse> response = target.getOrders("consumer-001");

        assertThat(response).singleElement()
                .extracting(OrderSummaryResponse::orderStatus)
                .isEqualTo("OUT_FOR_DELIVERY");
    }

    @Test
    @DisplayName("REQ-004: should_returnCancellationMessage_when_orderIsCancelled")
    void should_returnCancellationMessage_when_orderIsCancelled() {
        OrderEntity order = buildCancelledOrderEntity();
        when(orderRepository.findById("order-002")).thenReturn(Optional.of(order));

        OrderStatusResponse response = target.getOrderStatus("consumer-001", "order-002");

        assertThat(response.status()).isEqualTo("SYSTEM_CANCELLED");
        assertThat(response.cancellationMessageId()).isEqualTo("MSG-ORDER-008");
        assertThat(response.statusTimeline()).hasSize(2);
    }

    @Test
    @DisplayName("REQ-004: should_throwOrderNotFound_when_orderDoesNotExist")
    void should_throwOrderNotFound_when_orderDoesNotExist() {
        when(orderRepository.findById("order-999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> target.getOrderStatus("consumer-001", "order-999"))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    @DisplayName("REQ-004: should_throwForbidden_when_orderBelongsToOtherUser")
    void should_throwForbidden_when_orderBelongsToOtherUser() {
        OrderEntity order = buildOrderEntity();
        when(orderRepository.findById("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.getOrderStatus("consumer-999", "order-001"))
                .isInstanceOf(OrderAccessForbiddenException.class);
    }

            @Test
            @DisplayName("REQ-002: should_createOrder_when_requestIsValid")
            void should_createOrder_when_requestIsValid() {
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "credit_card",
                null,
                null,
                null,
                30,
                BigDecimal.valueOf(350),
                "iphone",
                true,
                List.of(
                    new CreateOrderRequest.OrderItemRequest("prod-001", 2),
                    new CreateOrderRequest.OrderItemRequest("prod-002", 1)));

            RestaurantEntity restaurant = new RestaurantEntity();
            restaurant.setRestaurantId("store-001");
            restaurant.setStatus("ACTIVE");

            ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
            profile.setUserId("consumer-001");
            profile.setDeliveryAddress("東京都渋谷区神宮前1-1-1");
            profile.setDeliveryLat(35.6653);
            profile.setDeliveryLon(139.7306);

            ProductEntity product1 = new ProductEntity();
            product1.setProductId("prod-001");
            product1.setRestaurantId("store-001");
            product1.setProductName("牛肉カルビ");
            product1.setUnitPrice(BigDecimal.valueOf(1500));
            product1.setStockQuantity(10);
            product1.setAvailableFlag(true);
            product1.setMenuTypeHeavy(1);

            ProductEntity product2 = new ProductEntity();
            product2.setProductId("prod-002");
            product2.setRestaurantId("store-001");
            product2.setProductName("豚肉ロース");
            product2.setUnitPrice(BigDecimal.valueOf(1200));
            product2.setStockQuantity(8);
            product2.setAvailableFlag(true);
            product2.setMenuTypeHeavy(0);

            when(restaurantRepository.findByRestaurantIdForUpdate("store-001")).thenReturn(Optional.of(restaurant));
            when(consumerDeliveryProfileRepository.findById("consumer-001")).thenReturn(Optional.of(profile));
            when(productRepository.findById("prod-001")).thenReturn(Optional.of(product1));
            when(productRepository.findById("prod-002")).thenReturn(Optional.of(product2));
            when(productRepository.decrementStockIfEnough(eq("prod-001"), eq(2), any(LocalDateTime.class))).thenReturn(1);
            when(productRepository.decrementStockIfEnough(eq("prod-002"), eq(1), any(LocalDateTime.class))).thenReturn(1);
            when(orderRepository.save(any(OrderEntity.class))).thenAnswer(invocation -> {
                OrderEntity savedOrder = invocation.getArgument(0);
                assertThat(savedOrder.getOrderDateTime()).isNotNull();
                assertThat(savedOrder.getDeliveryFee()).isEqualByComparingTo("350");
                assertThat(savedOrder.getItemCount()).isEqualTo(3);
                assertThat(savedOrder.getMenuTypeHeavy()).isEqualTo(1);
                assertThat(savedOrder.getIsFirstOrder()).isEqualTo(1);
                assertThat(savedOrder.getDeviceType()).isEqualTo("iphone");
                assertThat(savedOrder.getIsAppChannel()).isEqualTo(1);
                return savedOrder;
            });
            when(orderItemRepository.saveAll(any())).thenAnswer(invocation -> {
                Iterable<OrderItemEntity> savedItems = invocation.getArgument(0);
                assertThat(savedItems)
                        .extracting(OrderItemEntity::getLineNo)
                        .containsExactly(1, 2);
                return savedItems;
            });

            CreateOrderResponse response = target.createOrder("consumer-001", request);

            assertThat(response.orderId()).isNotBlank();
            assertThat(response.orderStatus()).isEqualTo("STORE_PENDING");
            verify(productRepository, times(1)).decrementStockIfEnough(eq("prod-001"), eq(2), any(LocalDateTime.class));
            verify(productRepository, times(1)).decrementStockIfEnough(eq("prod-002"), eq(1), any(LocalDateTime.class));
            verify(redisTemplate).delete("restaurant:store-001:pending_orders:v3");
            }

            @Test
            @DisplayName("REQ-009: should_returnExistingOrder_when_idempotencyKeyIsRetried")
            void should_returnExistingOrder_when_idempotencyKeyIsRetried() {
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "points",
                null,
                null,
                null,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("prod-001", 1)));
            OrderEntity existingOrder = new OrderEntity();
            existingOrder.setOrderId("order-existing");
            existingOrder.setConsumerUserId("consumer-001");
            existingOrder.setStatus("STORE_PENDING");
            when(orderRepository.findByIdempotencyKey("ai-order-EXEC-1"))
                .thenReturn(Optional.of(existingOrder));

            CreateOrderResponse response = target.createOrder(
                "consumer-001", request, "ai-order-EXEC-1");

            assertThat(response.orderId()).isEqualTo("order-existing");
            assertThat(response.orderStatus()).isEqualTo("STORE_PENDING");
            verify(orderRepository).lockIdempotencyKey("ai-order-EXEC-1");
            verify(productRepository, never()).findById(any());
            verify(orderRepository, never()).save(any());
            }

            @Test
            @DisplayName("REQ-009: should_rejectIdempotencyKey_when_ownedByAnotherConsumer")
            void should_rejectIdempotencyKey_when_ownedByAnotherConsumer() {
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "points",
                null,
                null,
                null,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("prod-001", 1)));
            OrderEntity existingOrder = new OrderEntity();
            existingOrder.setOrderId("order-other");
            existingOrder.setConsumerUserId("consumer-999");
            when(orderRepository.findByIdempotencyKey("ai-order-EXEC-1"))
                .thenReturn(Optional.of(existingOrder));

            assertThatThrownBy(() -> target.createOrder(
                "consumer-001", request, "ai-order-EXEC-1"))
                .isInstanceOf(DuplicateSubmissionException.class);
            }

            @Test
            @DisplayName("REQ-002: should_rejectIdempotencyKey_when_longerThan128Characters")
            void should_rejectIdempotencyKey_when_longerThan128Characters() {
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "credit_card",
                null,
                null,
                null,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("prod-001", 1)));

            assertThatThrownBy(() -> target.createOrder(
                "consumer-001", request, "a".repeat(128) + " "))
                .isInstanceOf(IdempotencyKeyValidationException.class)
                .hasMessage("冪等キーは128文字以下で指定してください。");
            verify(orderRepository, never()).lockIdempotencyKey(any());
            }

            @Test
            @DisplayName("REQ-002: should_rejectIdempotencyKey_when_blankValueExceeds128Characters")
            void should_rejectIdempotencyKey_when_blankValueExceeds128Characters() {
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "credit_card",
                null,
                null,
                null,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("prod-001", 1)));

            assertThatThrownBy(() -> target.createOrder(
                "consumer-001", request, " ".repeat(129)))
                .isInstanceOf(IdempotencyKeyValidationException.class);
            verify(orderRepository, never()).lockIdempotencyKey(any());
            }

            @Test
            @DisplayName("REQ-002: should_acceptIdempotencyKey_when_lengthIs128Characters")
            void should_acceptIdempotencyKey_when_lengthIs128Characters() {
            String idempotencyKey = "a".repeat(128);
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "credit_card",
                null,
                null,
                null,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("prod-001", 1)));
            OrderEntity existingOrder = new OrderEntity();
            existingOrder.setOrderId("order-existing");
            existingOrder.setConsumerUserId("consumer-001");
            existingOrder.setStatus("STORE_PENDING");
            when(orderRepository.findByIdempotencyKey(idempotencyKey))
                .thenReturn(Optional.of(existingOrder));

            CreateOrderResponse response = target.createOrder(
                "consumer-001", request, idempotencyKey);

            assertThat(response.orderId()).isEqualTo("order-existing");
            verify(orderRepository).lockIdempotencyKey(idempotencyKey);
            }

            @Test
            @DisplayName("REQ-002: should_queueOrder_when_restaurantIsProcessingAnotherOrder")
            void should_queueOrder_when_restaurantIsProcessingAnotherOrder() {
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "credit_card",
                null,
                null,
                null,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("prod-001", 1)));
            RestaurantEntity restaurant = new RestaurantEntity();
            restaurant.setRestaurantId("store-001");
            restaurant.setStatus("ACTIVE");
            ProductEntity product = new ProductEntity();
            product.setProductId("prod-001");
            product.setRestaurantId("store-001");
            product.setProductName("商品");
            product.setUnitPrice(BigDecimal.valueOf(1000));
            product.setStockQuantity(10);
            product.setAvailableFlag(true);
            when(restaurantRepository.findByRestaurantIdForUpdate("store-001"))
                .thenReturn(Optional.of(restaurant));
            when(productRepository.findById("prod-001")).thenReturn(Optional.of(product));
            when(productRepository.decrementStockIfEnough(eq("prod-001"), eq(1), any(LocalDateTime.class)))
                .thenReturn(1);

            CreateOrderResponse response = target.createOrder("consumer-001", request);

            assertThat(response.orderStatus()).isEqualTo("STORE_PENDING");
            verify(orderRepository).save(any(OrderEntity.class));
            }

            @Test
            @DisplayName("REQ-002: should_throwStockShortage_when_productUnavailable")
            void should_throwStockShortage_when_productUnavailable() {
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "credit_card",
                null,
                null,
                null,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("prod-001", 1)));

            RestaurantEntity restaurant = new RestaurantEntity();
            restaurant.setRestaurantId("store-001");
            restaurant.setStatus("ACTIVE");

            ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
            profile.setUserId("consumer-001");
            profile.setDeliveryAddress("東京都渋谷区神宮前1-1-1");
            profile.setDeliveryLat(35.6653);
            profile.setDeliveryLon(139.7306);

            ProductEntity product = new ProductEntity();
            product.setProductId("prod-001");
            product.setRestaurantId("store-001");
            product.setProductName("牛肉カルビ");
            product.setUnitPrice(BigDecimal.valueOf(1500));
            product.setStockQuantity(10);
            product.setAvailableFlag(false);

            when(restaurantRepository.findByRestaurantIdForUpdate("store-001")).thenReturn(Optional.of(restaurant));
            when(consumerDeliveryProfileRepository.findById("consumer-001")).thenReturn(Optional.of(profile));
            when(productRepository.findById("prod-001")).thenReturn(Optional.of(product));

            assertThatThrownBy(() -> target.createOrder("consumer-001", request))
                .isInstanceOf(StockShortageException.class);
            verify(productRepository, never()).decrementStockIfEnough(any(String.class), anyInt(), any(LocalDateTime.class));
            }

            @Test
            @DisplayName("REQ-002: should_throwMultiStoreOrder_when_itemsBelongToDifferentRestaurants")
            void should_throwMultiStoreOrder_when_itemsBelongToDifferentRestaurants() {
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "credit_card",
                null,
                null,
                null,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("prod-002", 1)));

            RestaurantEntity restaurant = new RestaurantEntity();
            restaurant.setRestaurantId("store-001");
            restaurant.setStatus("ACTIVE");

            ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
            profile.setUserId("consumer-001");
            profile.setDeliveryAddress("東京都渋谷区神宮前1-1-1");
            profile.setDeliveryLat(35.6653);
            profile.setDeliveryLon(139.7306);

            ProductEntity product = new ProductEntity();
            product.setProductId("prod-002");
            product.setRestaurantId("store-999");
            product.setProductName("他店舗商品");
            product.setUnitPrice(BigDecimal.valueOf(1200));
            product.setStockQuantity(10);
            product.setAvailableFlag(true);

            when(restaurantRepository.findByRestaurantIdForUpdate("store-001")).thenReturn(Optional.of(restaurant));
            when(consumerDeliveryProfileRepository.findById("consumer-001")).thenReturn(Optional.of(profile));
            when(productRepository.findById("prod-002")).thenReturn(Optional.of(product));

            assertThatThrownBy(() -> target.createOrder("consumer-001", request))
                .isInstanceOf(MultiStoreOrderException.class);
            verify(productRepository, never()).decrementStockIfEnough(any(String.class), anyInt(), any(LocalDateTime.class));
            }

            @Test
            @DisplayName("REQ-002: should_throwStockShortage_when_decrementFailsByConcurrentUpdate")
            void should_throwStockShortage_when_decrementFailsByConcurrentUpdate() {
            CreateOrderRequest request = new CreateOrderRequest(
                "store-001",
                "credit_card",
                null,
                null,
                null,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("prod-001", 2)));

            RestaurantEntity restaurant = new RestaurantEntity();
            restaurant.setRestaurantId("store-001");
            restaurant.setStatus("ACTIVE");

            ConsumerDeliveryProfileEntity profile = new ConsumerDeliveryProfileEntity();
            profile.setUserId("consumer-001");
            profile.setDeliveryAddress("東京都渋谷区神宮前1-1-1");
            profile.setDeliveryLat(35.6653);
            profile.setDeliveryLon(139.7306);

            ProductEntity product = new ProductEntity();
            product.setProductId("prod-001");
            product.setRestaurantId("store-001");
            product.setProductName("牛肉カルビ");
            product.setUnitPrice(BigDecimal.valueOf(1500));
            product.setStockQuantity(10);
            product.setAvailableFlag(true);

            when(restaurantRepository.findByRestaurantIdForUpdate("store-001")).thenReturn(Optional.of(restaurant));
            when(consumerDeliveryProfileRepository.findById("consumer-001")).thenReturn(Optional.of(profile));
            when(productRepository.findById("prod-001")).thenReturn(Optional.of(product));
            when(productRepository.decrementStockIfEnough(eq("prod-001"), eq(2), any(LocalDateTime.class))).thenReturn(0);

            assertThatThrownBy(() -> target.createOrder("consumer-001", request))
                .isInstanceOf(StockShortageException.class);
            }

    private OrderEntity buildOrderEntity() {
        OrderEntity order = newOrderEntity();
        setField(order, "orderId", "order-001");
        setField(order, "consumerUserId", "consumer-001");
        setField(order, "restaurantId", "restaurant-001");
        setField(order, "status", "OUT_FOR_DELIVERY");
        setField(order, "selectedCourierUserId", "courier-001");
        setField(order, "createdAt", LocalDateTime.parse("2026-07-31T10:00:00"));
        setField(order, "acceptedAt", LocalDateTime.parse("2026-07-31T10:05:00"));
        setField(order, "selectionStartedAt", LocalDateTime.parse("2026-07-31T10:06:00"));
        setField(order, "selectionCompletedAt", LocalDateTime.parse("2026-07-31T10:07:00"));
        setField(order, "cookingCompletedAt", LocalDateTime.parse("2026-07-31T10:20:00"));
        setField(order, "deliveryStartedAt", LocalDateTime.parse("2026-07-31T10:25:00"));
        setField(order, "deliveredAt", LocalDateTime.parse("2026-07-31T10:40:00"));
        return order;
    }

    private OrderEntity buildCancelledOrderEntity() {
        OrderEntity order = newOrderEntity();
        setField(order, "orderId", "order-002");
        setField(order, "consumerUserId", "consumer-001");
        setField(order, "restaurantId", "restaurant-001");
        setField(order, "status", "SYSTEM_CANCELLED");
        setField(order, "createdAt", LocalDateTime.parse("2026-07-31T09:00:00"));
        setField(order, "cancelledAt", LocalDateTime.parse("2026-07-31T09:10:00"));
        return order;
    }

    private OrderEntity newOrderEntity() {
        try {
            var constructor = OrderEntity.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (Exception e) {
            throw new IllegalStateException("OrderEntity を生成できませんでした", e);
        }
    }

    private void setField(Object target, String fieldName, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (Exception e) {
            throw new IllegalStateException("フィールド設定に失敗しました: " + fieldName, e);
        }
    }
}