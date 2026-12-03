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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CancelDeliverySelectionTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private ProductRepository productRepository;
    @Mock private RestaurantRepository restaurantRepository;
    @Mock private ConsumerDeliveryProfileRepository consumerDeliveryProfileRepository;
    @Mock private com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository;
    @Mock private com.nttdata.eats.orderinfo.order.repository.DeliveryCandidateRepository deliveryCandidateRepository;
    @Mock private DeliverySelectionQueueSender queueSender;

    @InjectMocks private DefaultOrderService target;

    @Test
    @DisplayName("UT-REQ-010-OI-SVC-009: should_cancelAndRestoreStockOnce_when_selectionHasNoCandidate")
    void should_cancelAndRestoreStockOnce_when_selectionHasNoCandidate() {
        OrderEntity order = buildOrder("DELIVERY_SELECTION_IN_PROGRESS", "selection-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderIdOrderByLineNoAsc("order-001"))
                .thenReturn(List.of(buildItem("product-001", 2), buildItem("product-001", 1), buildItem("product-002", 4)));
        when(productRepository.incrementStock(eq("product-001"), eq(3), any(LocalDateTime.class))).thenReturn(1);
        when(productRepository.incrementStock(eq("product-002"), eq(4), any(LocalDateTime.class))).thenReturn(1);

        boolean changed = target.cancelDeliverySelection("order-001", "selection-001", "NO_CANDIDATE");

        assertThat(changed).isTrue();
        assertThat(order.getStatus()).isEqualTo("SYSTEM_CANCELLED");
        assertThat(order.getCancelledAt()).isNotNull();
        verify(productRepository).incrementStock(eq("product-001"), eq(3), any(LocalDateTime.class));
        verify(productRepository).incrementStock(eq("product-002"), eq(4), any(LocalDateTime.class));
        verify(orderRepository).save(order);
    }

    @Test
    @DisplayName("UT-REQ-010-OI-SVC-010: should_ignoreDuplicateResult_when_orderAlreadyCancelled")
    void should_ignoreDuplicateResult_when_orderAlreadyCancelled() {
        OrderEntity order = buildOrder("SYSTEM_CANCELLED", "selection-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        boolean changed = target.cancelDeliverySelection("order-001", "selection-001", "NO_CANDIDATE");

        assertThat(changed).isFalse();
        verify(orderItemRepository, never()).findByOrderIdOrderByLineNoAsc(any());
        verify(productRepository, never()).incrementStock(any(), any(Integer.class), any(LocalDateTime.class));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("UT-REQ-010-OI-SVC-011: should_ignoreStaleResult_when_selectionRequestDoesNotMatch")
    void should_ignoreStaleResult_when_selectionRequestDoesNotMatch() {
        OrderEntity order = buildOrder("DELIVERY_SELECTION_IN_PROGRESS", "selection-002");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        boolean changed = target.cancelDeliverySelection("order-001", "selection-001", "TIMEOUT");

        assertThat(changed).isFalse();
        verify(productRepository, never()).incrementStock(any(), any(Integer.class), any(LocalDateTime.class));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("UT-REQ-010-OI-SVC-012: should_failWithoutCancelling_when_stockRestoreTargetIsMissing")
    void should_failWithoutCancelling_when_stockRestoreTargetIsMissing() {
        OrderEntity order = buildOrder("DELIVERY_SELECTION_IN_PROGRESS", "selection-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderIdOrderByLineNoAsc("order-001"))
                .thenReturn(List.of(buildItem("product-001", 2)));
        when(productRepository.incrementStock(eq("product-001"), eq(2), any(LocalDateTime.class))).thenReturn(0);

        assertThatThrownBy(() -> target.cancelDeliverySelection("order-001", "selection-001", "NO_CANDIDATE"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("product-001");

        assertThat(order.getStatus()).isEqualTo("DELIVERY_SELECTION_IN_PROGRESS");
        verify(orderRepository, never()).save(any());
    }

    private OrderEntity buildOrder(String status, String selectionRequestId) {
        OrderEntity order = new OrderEntity();
        order.setOrderId("order-001");
        order.setStatus(status);
        order.setSelectionRequestId(selectionRequestId);
        return order;
    }

    private OrderItemEntity buildItem(String productId, int quantity) {
        OrderItemEntity item = new OrderItemEntity();
        item.setProductId(productId);
        item.setQuantity(quantity);
        return item;
    }
}