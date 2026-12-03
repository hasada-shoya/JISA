package com.nttdata.eats.orderinfo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.nttdata.eats.orderinfo.order.entity.ConsumerDeliveryProfileEntity;
import com.nttdata.eats.orderinfo.order.entity.OrderEntity;
import com.nttdata.eats.orderinfo.order.entity.OrderItemEntity;
import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import com.nttdata.eats.orderinfo.order.exception.InvalidOrderStatusTransitionException;
import com.nttdata.eats.orderinfo.order.exception.OrderAccessForbiddenException;
import com.nttdata.eats.orderinfo.order.exception.OrderNotFoundException;
import com.nttdata.eats.orderinfo.order.repository.ConsumerDeliveryProfileRepository;
import com.nttdata.eats.orderinfo.order.repository.OrderItemRepository;
import com.nttdata.eats.orderinfo.order.repository.OrderRepository;
import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.sqs.DeliverySelectionMessage;
import com.nttdata.eats.orderinfo.sqs.DeliverySelectionQueueSender;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * DefaultOrderService#startDeliverySelection 単体テスト。
 */
@ExtendWith(MockitoExtension.class)
class StartDeliverySelectionTest {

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
    private com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository;

    @Mock
    private com.nttdata.eats.orderinfo.order.repository.DeliveryCandidateRepository deliveryCandidateRepository;

    @Mock
    private DeliverySelectionQueueSender queueSender;

    @InjectMocks
    private DefaultOrderService target;

    // --------- 正常系 ---------

    /**
     * UT-REQ-010-OI-SVC-001: ステータスが STORE_ACCEPTED の注文に対して
     * startDeliverySelection() を呼んだ場合、ステータスが
     * DELIVERY_SELECTION_IN_PROGRESS に更新され SQS 送信が行われること。
     */
    @Test
    @DisplayName("UT-REQ-010-OI-SVC-001: should_updateStatusAndSendSqs_when_storeAccepted")
    void testStartDeliverySelection_Success() {
        OrderEntity order = buildOrder("order-001", "STORE_ACCEPTED", "restaurant-01", "user-consumer-01");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));
        when(orderRepository.save(any(OrderEntity.class))).thenReturn(order);

        RestaurantEntity restaurant = buildRestaurant("restaurant-01", "東京都渋谷区1-1-1", 35.658, 139.701);
        when(restaurantRepository.findById("restaurant-01")).thenReturn(Optional.of(restaurant));

        ConsumerDeliveryProfileEntity profile = buildProfile("user-consumer-01", "東京都新宿区2-2-2", 35.689, 139.692);
        when(consumerDeliveryProfileRepository.findById("user-consumer-01")).thenReturn(Optional.of(profile));

        OrderItemEntity item = buildOrderItem("order-001", "P-001", "ラーメン", 2);
        when(orderItemRepository.findByOrderIdOrderByLineNoAsc("order-001")).thenReturn(List.of(item));

        doNothing().when(queueSender).send(any(DeliverySelectionMessage.class));

        target.startDeliverySelection("order-001");

        // ステータスが更新されること
        ArgumentCaptor<OrderEntity> orderCaptor = ArgumentCaptor.forClass(OrderEntity.class);
        verify(orderRepository).save(orderCaptor.capture());
        OrderEntity saved = orderCaptor.getValue();
        assertThat(saved.getStatus()).isEqualTo("DELIVERY_SELECTION_IN_PROGRESS");
        assertThat(saved.getSelectionStartedAt()).isNotNull();
        assertThat(saved.getSelectionRequestId()).isNotNull();

        // SQS が送信されること
        ArgumentCaptor<DeliverySelectionMessage> msgCaptor = ArgumentCaptor.forClass(DeliverySelectionMessage.class);
        verify(queueSender).send(msgCaptor.capture());
        DeliverySelectionMessage msg = msgCaptor.getValue();
        assertThat(msg.orderId()).isEqualTo("order-001");
        assertThat(msg.storeAddress()).isEqualTo("東京都渋谷区1-1-1");
        assertThat(msg.customerAddress()).isEqualTo("東京都新宿区2-2-2");
        assertThat(msg.items()).hasSize(1);
        assertThat(msg.items().get(0).productId()).isEqualTo("P-001");
    }

    // --------- 異常系 ---------

    /**
     * UT-REQ-010-OI-SVC-002: 注文が存在しない場合、OrderNotFoundException がスローされること。
     */
    @Test
    @DisplayName("UT-REQ-010-OI-SVC-002: should_throwOrderNotFound_when_orderDoesNotExist")
    void testStartDeliverySelection_Failure_OrderNotFound() {
        when(orderRepository.findByOrderIdForUpdate("order-999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> target.startDeliverySelection("order-999"))
                .isInstanceOf(OrderNotFoundException.class);

        verify(queueSender, never()).send(any());
    }

    /**
     * UT-REQ-010-OI-SVC-003: ステータスが STORE_ACCEPTED でない場合（例: STORE_PENDING）、
     * InvalidOrderStatusTransitionException がスローされること。
     */
    @Test
    @DisplayName("UT-REQ-010-OI-SVC-003: should_throwInvalidTransition_when_statusIsNotStoreAccepted")
    void testStartDeliverySelection_Failure_InvalidStatus() {
        OrderEntity order = buildOrder("order-002", "STORE_PENDING", "restaurant-01", "user-consumer-01");
        when(orderRepository.findByOrderIdForUpdate("order-002")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.startDeliverySelection("order-002"))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);

        verify(orderRepository, never()).save(any());
        verify(queueSender, never()).send(any());
    }

    /**
     * UT-REQ-010-OI-SVC-004: すでに DELIVERY_SELECTION_IN_PROGRESS の場合、
     * InvalidOrderStatusTransitionException がスローされること（二重実行防止）。
     */
    @Test
    @DisplayName("UT-REQ-010-OI-SVC-004: should_throwInvalidTransition_when_alreadyInProgress")
    void testStartDeliverySelection_Failure_AlreadyInProgress() {
        OrderEntity order = buildOrder("order-003", "DELIVERY_SELECTION_IN_PROGRESS", "restaurant-01", "user-consumer-01");
        when(orderRepository.findByOrderIdForUpdate("order-003")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.startDeliverySelection("order-003"))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);

        verify(queueSender, never()).send(any());
    }

    /**
     * UT-REQ-010-OI-SVC-005: SQS 送信が失敗した場合、RuntimeException がスローされること。
     */
    @Test
    @DisplayName("UT-REQ-010-OI-SVC-005: should_throwRuntimeException_when_sqsSendFails")
    void testStartDeliverySelection_Failure_SqsSendFails() {
        OrderEntity order = buildOrder("order-004", "STORE_ACCEPTED", "restaurant-01", "user-consumer-01");
        when(orderRepository.findByOrderIdForUpdate("order-004")).thenReturn(Optional.of(order));
        when(orderRepository.save(any(OrderEntity.class))).thenReturn(order);

        RestaurantEntity restaurant = buildRestaurant("restaurant-01", "東京都渋谷区1-1-1", 35.658, 139.701);
        when(restaurantRepository.findById("restaurant-01")).thenReturn(Optional.of(restaurant));

        ConsumerDeliveryProfileEntity profile = buildProfile("user-consumer-01", "東京都新宿区2-2-2", 35.689, 139.692);
        when(consumerDeliveryProfileRepository.findById("user-consumer-01")).thenReturn(Optional.of(profile));

        when(orderItemRepository.findByOrderIdOrderByLineNoAsc("order-004")).thenReturn(List.of());
        doThrow(new RuntimeException("SQS送信失敗: テスト用エラー")).when(queueSender).send(any());

        assertThatThrownBy(() -> target.startDeliverySelection("order-004"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("SQS送信失敗");
    }

    @Test
    @DisplayName("UT-REQ-010-OI-SVC-006: should_acceptOrderAndSendSqs_when_restaurantOwnsPendingOrder")
    void testAcceptOrderFromRestaurant_Success() {
        OrderEntity order = buildOrder("order-005", "STORE_PENDING", "restaurant-01", "user-consumer-01");
        when(orderRepository.findByOrderIdForUpdate("order-005")).thenReturn(Optional.of(order));
        when(orderRepository.save(any(OrderEntity.class))).thenReturn(order);

        RestaurantEntity restaurant = buildRestaurant("restaurant-01", "東京都渋谷区1-1-1", 35.658, 139.701);
        when(restaurantRepository.findByCognitoSub("cognito-sub-restaurant-01"))
            .thenReturn(Optional.of(restaurant));
        when(restaurantRepository.findById("restaurant-01")).thenReturn(Optional.of(restaurant));

        ConsumerDeliveryProfileEntity profile = buildProfile("user-consumer-01", "東京都新宿区2-2-2", 35.689, 139.692);
        when(consumerDeliveryProfileRepository.findById("user-consumer-01")).thenReturn(Optional.of(profile));

        when(orderItemRepository.findByOrderIdOrderByLineNoAsc("order-005")).thenReturn(List.of());

        target.acceptOrderFromRestaurant("cognito-sub-restaurant-01", "order-005");

        verify(queueSender).send(any(DeliverySelectionMessage.class));
        assertThat(order.getAcceptedAt()).isNotNull();
        assertThat(order.getStatus()).isEqualTo("DELIVERY_SELECTION_IN_PROGRESS");
    }

    @Test
    @DisplayName("UT-REQ-010-OI-SVC-007: should_throwForbidden_when_restaurantDoesNotOwnOrder")
    void testAcceptOrderFromRestaurant_Forbidden() {
        OrderEntity order = buildOrder("order-006", "STORE_PENDING", "restaurant-02", "user-consumer-01");
        when(orderRepository.findByOrderIdForUpdate("order-006")).thenReturn(Optional.of(order));
        RestaurantEntity restaurant = buildRestaurant("restaurant-01", "東京都渋谷区1-1-1", 35.658, 139.701);
        when(restaurantRepository.findByCognitoSub("cognito-sub-restaurant-01"))
                .thenReturn(Optional.of(restaurant));

        assertThatThrownBy(() -> target.acceptOrderFromRestaurant("cognito-sub-restaurant-01", "order-006"))
                .isInstanceOf(OrderAccessForbiddenException.class);

        verify(queueSender, never()).send(any());
    }

    @Test
    @DisplayName("UT-REQ-010-OI-SVC-008: should_throwForbidden_when_cognitoSubIsNotMapped")
    void testAcceptOrderFromRestaurant_Forbidden_UnmappedSub() {
        OrderEntity order = buildOrder("order-007", "STORE_PENDING", "restaurant-01", "user-consumer-01");
        when(orderRepository.findByOrderIdForUpdate("order-007")).thenReturn(Optional.of(order));
        when(restaurantRepository.findByCognitoSub("unknown-sub")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> target.acceptOrderFromRestaurant("unknown-sub", "order-007"))
                .isInstanceOf(OrderAccessForbiddenException.class);

        verify(queueSender, never()).send(any());
    }

    @Test
    @DisplayName("UT-REQ-010-OI-SVC-009: should_startDeliverySelection_when_orderAlreadyAcceptedByRestaurantApp")
    void testAcceptOrderFromRestaurant_IdempotentWhenAlreadyAccepted() {
        OrderEntity order = buildOrder("order-008", "STORE_ACCEPTED", "restaurant-01", "user-consumer-01");
        when(orderRepository.findByOrderIdForUpdate("order-008")).thenReturn(Optional.of(order));
        when(orderRepository.save(any(OrderEntity.class))).thenReturn(order);

        RestaurantEntity restaurant = buildRestaurant("restaurant-01", "東京都渋谷区1-1-1", 35.658, 139.701);
        when(restaurantRepository.findByCognitoSub("cognito-sub-restaurant-01"))
            .thenReturn(Optional.of(restaurant));
        when(restaurantRepository.findById("restaurant-01")).thenReturn(Optional.of(restaurant));

        ConsumerDeliveryProfileEntity profile = buildProfile("user-consumer-01", "東京都新宿区2-2-2", 35.689, 139.692);
        when(consumerDeliveryProfileRepository.findById("user-consumer-01")).thenReturn(Optional.of(profile));

        when(orderItemRepository.findByOrderIdOrderByLineNoAsc("order-008")).thenReturn(List.of());

        target.acceptOrderFromRestaurant("cognito-sub-restaurant-01", "order-008");

        verify(queueSender).send(any(DeliverySelectionMessage.class));
        assertThat(order.getStatus()).isEqualTo("DELIVERY_SELECTION_IN_PROGRESS");
    }

    @Test
    @DisplayName("UT-REQ-010-OI-SVC-010: should_throwInvalidStatusTransition_when_orderAlreadyProgressedPastAccepted")
    void testAcceptOrderFromRestaurant_InvalidTransitionWhenAlreadyProgressed() {
        OrderEntity order = buildOrder("order-009", "DELIVERY_SELECTION_IN_PROGRESS", "restaurant-01", "user-consumer-01");
        when(orderRepository.findByOrderIdForUpdate("order-009")).thenReturn(Optional.of(order));
        RestaurantEntity restaurant = buildRestaurant("restaurant-01", "東京都渋谷区1-1-1", 35.658, 139.701);
        when(restaurantRepository.findByCognitoSub("cognito-sub-restaurant-01"))
            .thenReturn(Optional.of(restaurant));

        assertThatThrownBy(() -> target.acceptOrderFromRestaurant("cognito-sub-restaurant-01", "order-009"))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);

        verify(queueSender, never()).send(any());
    }

    // --------- ヘルパー ---------

    private OrderEntity buildOrder(String orderId, String status, String restaurantId, String consumerUserId) {
        OrderEntity o = new OrderEntity();
        o.setOrderId(orderId);
        o.setStatus(status);
        o.setRestaurantId(restaurantId);
        o.setConsumerUserId(consumerUserId);
        return o;
    }

    private RestaurantEntity buildRestaurant(String id, String address, double lat, double lon) {
        RestaurantEntity r = new RestaurantEntity();
        r.setRestaurantId(id);
        r.setAddress(address);
        r.setStoreLat(lat);
        r.setStoreLon(lon);
        return r;
    }

    private ConsumerDeliveryProfileEntity buildProfile(String userId, String address, double lat, double lon) {
        ConsumerDeliveryProfileEntity p = new ConsumerDeliveryProfileEntity();
        p.setUserId(userId);
        p.setDeliveryAddress(address);
        p.setDeliveryLat(lat);
        p.setDeliveryLon(lon);
        return p;
    }

    private OrderItemEntity buildOrderItem(String orderId, String productId, String productName, int quantity) {
        OrderItemEntity item = new OrderItemEntity();
        item.setOrderId(orderId);
        item.setProductId(productId);
        item.setProductName(productName);
        item.setQuantity(quantity);
        return item;
    }
}
