package com.nttdata.eats.orderinfo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nttdata.eats.orderinfo.order.entity.OrderEntity;
import com.nttdata.eats.orderinfo.order.entity.OrderItemEntity;
import com.nttdata.eats.orderinfo.order.exception.InvalidOrderStatusTransitionException;
import com.nttdata.eats.orderinfo.order.exception.OrderAccessForbiddenException;
import com.nttdata.eats.orderinfo.order.repository.ConsumerDeliveryProfileRepository;
import com.nttdata.eats.orderinfo.order.repository.OrderItemRepository;
import com.nttdata.eats.orderinfo.order.repository.OrderRepository;
import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.sqs.DeliverySelectionQueueSender;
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
class CancelOrderByConsumerTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private ProductRepository productRepository;
    @Mock private RestaurantRepository restaurantRepository;
    @Mock private ConsumerDeliveryProfileRepository consumerDeliveryProfileRepository;
    @Mock private com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository;
    @Mock private com.nttdata.eats.orderinfo.order.repository.DeliveryCandidateRepository deliveryCandidateRepository;
    @Mock private DeliverySelectionQueueSender queueSender;
    @Mock private RedisTemplate<String, Object> redisTemplate;

    @InjectMocks private DefaultOrderService target;

    @Test
    @DisplayName("UT-REQ-004-SVC-010: should_cancelAndRestoreStock_when_orderIsCancelableAndOwnedByConsumer")
    void should_cancelAndRestoreStock_when_orderIsCancelableAndOwnedByConsumer() {
        OrderEntity order = buildOrder("STORE_PENDING", "consumer-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderIdOrderByLineNoAsc("order-001"))
                .thenReturn(List.of(buildItem("product-001", 2)));
        when(productRepository.incrementStock(eq("product-001"), eq(2), any(LocalDateTime.class))).thenReturn(1);

        target.cancelOrderByConsumer("consumer-001", "order-001");

        assertThat(order.getStatus()).isEqualTo("USER_CANCELLED");
        assertThat(order.getCancelledAt()).isNotNull();
        verify(productRepository).incrementStock(eq("product-001"), eq(2), any(LocalDateTime.class));
        verify(orderRepository).save(order);
    }

    @Test
    @DisplayName("UT-REQ-004-SVC-011: should_rejectCancellation_when_orderIsNotOwnedByConsumer")
    void should_rejectCancellation_when_orderIsNotOwnedByConsumer() {
        OrderEntity order = buildOrder("STORE_PENDING", "consumer-002");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.cancelOrderByConsumer("consumer-001", "order-001"))
                .isInstanceOf(OrderAccessForbiddenException.class);

        verify(orderItemRepository, never()).findByOrderIdOrderByLineNoAsc(any());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("UT-REQ-004-SVC-012: should_rejectCancellation_when_orderIsAlreadyReceived")
    void should_rejectCancellation_when_orderIsAlreadyReceived() {
        OrderEntity order = buildOrder("RECEIVED", "consumer-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.cancelOrderByConsumer("consumer-001", "order-001"))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);

        verify(orderItemRepository, never()).findByOrderIdOrderByLineNoAsc(any());
        verify(orderRepository, never()).save(any());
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
    @DisplayName("UT-REQ-004-SVC-019: should_rejectCancellation_when_orderIsNotPending")
    void should_rejectCancellation_when_orderIsNotPending(String status) {
        OrderEntity order = buildOrder(status, "consumer-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.cancelOrderByConsumer("consumer-001", "order-001"))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);

        assertThat(order.getStatus()).isEqualTo(status);
        assertThat(order.getCancelledAt()).isNull();
        verify(orderItemRepository, never()).findByOrderIdOrderByLineNoAsc(any());
        verify(productRepository, never()).incrementStock(any(), any(Integer.class), any(LocalDateTime.class));
        verify(orderRepository, never()).deleteDeliveryCandidatesByOrderId(any());
        verify(orderRepository, never()).save(any());
        verify(redisTemplate, never()).delete(any(String.class));
    }

    @Test
    @DisplayName("UT-REQ-004-SVC-013: should_rejectCancellation_when_orderIsAssigned")
    void should_rejectCancellation_when_orderIsAssigned() {
        OrderEntity order = buildOrder("DELIVERY_ASSIGNED", "consumer-001");
        order.setSelectedCourierUserId("courier-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.cancelOrderByConsumer("consumer-001", "order-001"))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);

        assertThat(order.getSelectedCourierUserId()).isEqualTo("courier-001");
        verify(orderItemRepository, never()).findByOrderIdOrderByLineNoAsc(any());
        verify(orderRepository, never()).deleteDeliveryCandidatesByOrderId(any());
        verify(orderRepository, never()).save(any());
        verify(redisTemplate, never()).delete(any(String.class));
    }

    @Test
    @DisplayName("UT-REQ-004-SVC-016: should_notInvalidateCourierCache_when_cancelledOrderIsUnassigned")
    void should_notInvalidateCourierCache_when_cancelledOrderIsUnassigned() {
        OrderEntity order = buildOrder("STORE_PENDING", "consumer-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderIdOrderByLineNoAsc("order-001"))
                .thenReturn(List.of(buildItem("product-001", 1)));
        when(productRepository.incrementStock(eq("product-001"), eq(1), any(LocalDateTime.class))).thenReturn(1);

        target.cancelOrderByConsumer("consumer-001", "order-001");

        verify(redisTemplate, never()).delete(any(String.class));
    }

    @Test
    @DisplayName("UT-REQ-004-SVC-014: should_rejectCancellation_when_orderIsSystemCancelled")
    void should_rejectCancellation_when_orderIsSystemCancelled() {
        assertCancellationRejected("SYSTEM_CANCELLED");
    }

    @Test
    @DisplayName("UT-REQ-004-SVC-015: should_rejectCancellation_when_orderIsUserCancelled")
    void should_rejectCancellation_when_orderIsUserCancelled() {
        assertCancellationRejected("USER_CANCELLED");
    }

    private void assertCancellationRejected(String status) {
        OrderEntity order = buildOrder(status, "consumer-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.cancelOrderByConsumer("consumer-001", "order-001"))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);

        verify(orderRepository, never()).deleteDeliveryCandidatesByOrderId(any());
        verify(orderRepository, never()).save(any());
    }

    private OrderEntity buildOrder(String status, String consumerUserId) {
        OrderEntity order = new OrderEntity();
        order.setOrderId("order-001");
        order.setConsumerUserId(consumerUserId);
        order.setStatus(status);
        return order;
    }

    private OrderItemEntity buildItem(String productId, int quantity) {
        OrderItemEntity item = new OrderItemEntity();
        item.setProductId(productId);
        item.setQuantity(quantity);
        return item;
    }

}