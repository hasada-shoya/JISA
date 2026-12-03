package com.nttdata.eats.deliveryapp.delivery.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nttdata.eats.deliveryapp.delivery.dto.ActionResult;
import com.nttdata.eats.deliveryapp.delivery.entity.OrderEntity;
import com.nttdata.eats.deliveryapp.delivery.exception.DeliveryOperationException;
import com.nttdata.eats.deliveryapp.delivery.repository.DeliveryCandidateRepository;
import com.nttdata.eats.deliveryapp.delivery.repository.OrderRepository;
import com.nttdata.eats.deliveryapp.common.api.DeliveryAuditLog;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;

/**
 * REQ-007 startDelivery / completeDelivery の単体テスト。
 */
@ExtendWith(MockitoExtension.class)
class DefaultDeliveryServiceReq007Test {

    @Mock
    private DeliveryCandidateRepository candidateRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private DeliveryAuditLog auditLog;

    @InjectMocks
    private DefaultDeliveryService target;

    // UT-REQ-007-DA-001: startDelivery 正常系（COOKING_COMPLETED → OUT_FOR_DELIVERY）
    @Test
    @DisplayName("UT-REQ-007-DA-001: startDelivery 正常系（COOKING_COMPLETED → OUT_FOR_DELIVERY）")
    void startDelivery_success_fromCookingCompleted() {
        OrderEntity order = buildOrder("order-001", "COOKING_COMPLETED", "courier-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));
        when(orderRepository.save(any())).thenReturn(order);

        ActionResult result = target.startDelivery("courier-001", "order-001");

        assertThat(result.messageId()).isEqualTo("MSG-DELIVERY-004");
        assertThat(order.getStatus()).isEqualTo("OUT_FOR_DELIVERY");
        verify(orderRepository).save(order);
    }

    // UT-REQ-007-DA-002: startDelivery 異常系（status が COOKING_COMPLETED でない → 409）
    @Test
    @DisplayName("UT-REQ-007-DA-002: startDelivery 異常系（status が COOKING_COMPLETED でない → 409）")
    void startDelivery_invalidStatus_throwsConflict() {
        OrderEntity order = buildOrder("order-001", "DELIVERY_ASSIGNED", "courier-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.startDelivery("courier-001", "order-001"))
                .isInstanceOf(DeliveryOperationException.class)
                .satisfies(ex -> {
                    DeliveryOperationException e = (DeliveryOperationException) ex;
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getMessageId()).isEqualTo("MSG-ORDER-005");
                });
    }

    // UT-REQ-007-DA-003: startDelivery 異常系（courier 不一致 → 403）
    @Test
    @DisplayName("UT-REQ-007-DA-003: startDelivery 異常系（courier 不一致 → 403）")
    void startDelivery_courierMismatch_throwsForbidden() {
        OrderEntity order = buildOrder("order-001", "COOKING_COMPLETED", "courier-999");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.startDelivery("courier-001", "order-001"))
                .isInstanceOf(DeliveryOperationException.class)
                .satisfies(ex -> {
                    DeliveryOperationException e = (DeliveryOperationException) ex;
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getMessageId()).isEqualTo("MSG-AUTH-003");
                });
        verify(auditLog).logAuthorizationFailure(
            "START_DELIVERY", "order-001", "courier-001", "courier-999");
    }

    // UT-REQ-007-DA-004: startDelivery 異常系（注文なし → 404）
    @Test
    @DisplayName("UT-REQ-007-DA-004: startDelivery 異常系（注文なし → 404）")
    void startDelivery_orderNotFound_throwsNotFound() {
        when(orderRepository.findByOrderIdForUpdate("order-999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> target.startDelivery("courier-001", "order-999"))
                .isInstanceOf(DeliveryOperationException.class)
                .satisfies(ex -> {
                    DeliveryOperationException e = (DeliveryOperationException) ex;
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getMessageId()).isEqualTo("MSG-ORDER-004");
                });
    }

    // UT-REQ-007-DA-005: completeDelivery 正常系（OUT_FOR_DELIVERY → DELIVERED）
    @Test
    @DisplayName("UT-REQ-007-DA-005: completeDelivery 正常系（OUT_FOR_DELIVERY → DELIVERED）")
    void completeDelivery_success_fromOutForDelivery() {
        OrderEntity order = buildOrder("order-001", "OUT_FOR_DELIVERY", "courier-001");
        order.setOrderDateTime(LocalDateTime.now().minusMinutes(30));
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));
        when(orderRepository.save(any())).thenReturn(order);

        ActionResult result = target.completeDelivery("courier-001", "order-001");

        assertThat(result.messageId()).isEqualTo("MSG-DELIVERY-005");
        assertThat(order.getStatus()).isEqualTo("DELIVERED");
        assertThat(order.getDeliveryTimeMin()).isBetween(
            BigDecimal.valueOf(29.99), BigDecimal.valueOf(30.01));
        verify(orderRepository).save(order);
    }

    // UT-REQ-007-DA-006: completeDelivery 異常系（status が OUT_FOR_DELIVERY でない → 409）
    @Test
    @DisplayName("UT-REQ-007-DA-006: completeDelivery 異常系（status が OUT_FOR_DELIVERY でない → 409）")
    void completeDelivery_invalidStatus_throwsConflict() {
        OrderEntity order = buildOrder("order-001", "COOKING_COMPLETED", "courier-001");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.completeDelivery("courier-001", "order-001"))
                .isInstanceOf(DeliveryOperationException.class)
                .satisfies(ex -> {
                    DeliveryOperationException e = (DeliveryOperationException) ex;
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getMessageId()).isEqualTo("MSG-ORDER-005");
                });
    }

    // UT-REQ-007-DA-007: completeDelivery 異常系（courier 不一致 → 403）
    @Test
    @DisplayName("UT-REQ-007-DA-007: completeDelivery 異常系（courier 不一致 → 403）")
    void completeDelivery_courierMismatch_throwsForbidden() {
        OrderEntity order = buildOrder("order-001", "OUT_FOR_DELIVERY", "courier-999");
        when(orderRepository.findByOrderIdForUpdate("order-001")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> target.completeDelivery("courier-001", "order-001"))
                .isInstanceOf(DeliveryOperationException.class)
                .satisfies(ex -> {
                    DeliveryOperationException e = (DeliveryOperationException) ex;
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getMessageId()).isEqualTo("MSG-AUTH-003");
                });
        verify(auditLog).logAuthorizationFailure(
            "COMPLETE_DELIVERY", "order-001", "courier-001", "courier-999");
    }

    // ---- ヘルパー ----

    private OrderEntity buildOrder(String orderId, String status, String selectedCourierUserId) {
        OrderEntity order = newOrderEntity();
        setField(order, "orderId", orderId);
        setField(order, "status", status);
        setField(order, "selectedCourierUserId", selectedCourierUserId);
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
