package com.nttdata.eats.orderinfo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nttdata.eats.orderinfo.order.dto.ReceiveCompleteResponse;
import com.nttdata.eats.orderinfo.order.entity.OrderEntity;
import com.nttdata.eats.orderinfo.order.exception.InvalidOrderStatusTransitionException;
import com.nttdata.eats.orderinfo.order.exception.OrderAccessForbiddenException;
import com.nttdata.eats.orderinfo.order.exception.OrderNotFoundException;
import com.nttdata.eats.orderinfo.order.repository.ConsumerDeliveryProfileRepository;
import com.nttdata.eats.orderinfo.order.repository.OrderItemRepository;
import com.nttdata.eats.orderinfo.order.repository.OrderRepository;
import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.sqs.DeliverySelectionQueueSender;
import java.lang.reflect.Field;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * REQ-007 受取完了 receiveComplete の単体テスト。
 * POST /api/orders/{orderId}/receive-complete (order-info ECS, port 8080)
 */
@ExtendWith(MockitoExtension.class)
class ReceiveCompleteServiceReq007Test {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private DeliverySelectionQueueSender queueSender;

    @Mock
    private RestaurantRepository restaurantRepository;

    @Mock
    private ConsumerDeliveryProfileRepository consumerDeliveryProfileRepository;

    @Mock
    private com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository;

    @Mock
    private com.nttdata.eats.orderinfo.order.repository.DeliveryCandidateRepository deliveryCandidateRepository;

    @InjectMocks
    private DefaultOrderService target;

    // UT-REQ-007-OI-001: receiveComplete 正常系（DELIVERED → RECEIVED）
    @Test
    @DisplayName("UT-REQ-007-OI-001: receiveComplete 正常系（DELIVERED → RECEIVED）")
    void receiveComplete_success_fromDelivered() {
        OrderEntity order = buildOrder("order-001", "consumer-001", "DELIVERED");
        when(orderRepository.findById("order-001")).thenReturn(Optional.of(order));
        when(orderRepository.save(any())).thenReturn(order);

        ReceiveCompleteResponse result = target.receiveComplete("consumer-001", "order-001");

        assertThat(result.orderId()).isEqualTo("order-001");
        assertThat(result.status()).isEqualTo("RECEIVED");
        assertThat(result.messageId()).isEqualTo("MSG-ORDER-007");
        assertThat(result.receivedAt()).isNotNull();
        assertThat(order.getStatus()).isEqualTo("RECEIVED");
        assertThat(order.getReceivedAt()).isNotNull();
        verify(orderRepository).save(order);
    }

    // UT-REQ-007-OI-002: receiveComplete 異常系（status が DELIVERED でない → InvalidOrderStatusTransitionException）
    @Test
    @DisplayName("UT-REQ-007-OI-002: receiveComplete 異常系（status が DELIVERED でない → 409）")
    void receiveComplete_invalidStatus_throwsInvalidTransition() {
        OrderEntity order = buildOrder("order-001", "consumer-001", "OUT_FOR_DELIVERY");
        when(orderRepository.findById("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.receiveComplete("consumer-001", "order-001"))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);
    }

    // UT-REQ-007-OI-003: receiveComplete 異常系（consumer 不一致 → OrderAccessForbiddenException）
    @Test
    @DisplayName("UT-REQ-007-OI-003: receiveComplete 異常系（consumer 不一致 → 403）")
    void receiveComplete_consumerMismatch_throwsForbidden() {
        OrderEntity order = buildOrder("order-001", "consumer-999", "DELIVERED");
        when(orderRepository.findById("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.receiveComplete("consumer-001", "order-001"))
                .isInstanceOf(OrderAccessForbiddenException.class);
    }

    // UT-REQ-007-OI-004: receiveComplete 異常系（注文なし → OrderNotFoundException）
    @Test
    @DisplayName("UT-REQ-007-OI-004: receiveComplete 異常系（注文なし → 404）")
    void receiveComplete_orderNotFound_throwsNotFound() {
        when(orderRepository.findById("order-999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> target.receiveComplete("consumer-001", "order-999"))
                .isInstanceOf(OrderNotFoundException.class);
    }

    // ---- ヘルパー ----

    private OrderEntity buildOrder(String orderId, String consumerUserId, String status) {
        OrderEntity order = newOrderEntity();
        setField(order, "orderId", orderId);
        setField(order, "consumerUserId", consumerUserId);
        setField(order, "status", status);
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
