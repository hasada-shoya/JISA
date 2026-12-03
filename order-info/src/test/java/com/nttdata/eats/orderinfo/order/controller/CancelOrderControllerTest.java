package com.nttdata.eats.orderinfo.order.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nttdata.eats.orderinfo.common.api.ApiExceptionHandler;
import com.nttdata.eats.orderinfo.common.security.JwtAuthenticationFilter;
import com.nttdata.eats.orderinfo.common.security.RestAuthenticationEntryPoint;
import com.nttdata.eats.orderinfo.common.security.SecurityConfig;
import com.nttdata.eats.orderinfo.order.dto.CancelOrderResponse;
import com.nttdata.eats.orderinfo.order.exception.InvalidOrderStatusTransitionException;
import com.nttdata.eats.orderinfo.order.service.DeliveryTimeService;
import com.nttdata.eats.orderinfo.order.service.OrderService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = OrderController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, RestAuthenticationEntryPoint.class, ApiExceptionHandler.class})
class CancelOrderControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private OrderService orderService;
    @MockBean private DeliveryTimeService deliveryTimeService;
    @MockBean private com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository;

    @Test
    @DisplayName("UT-REQ-004-CTL-009: should_return200_when_consumerCancelsOwnedOrder")
    void should_return200_when_consumerCancelsOwnedOrder() throws Exception {
        LocalDateTime cancelledAt = LocalDateTime.parse("2026-08-10T15:00:00");
        when(orderService.cancelOrderByConsumer("consumer-001", "order-001"))
                .thenReturn(new CancelOrderResponse(
                        "order-001", "USER_CANCELLED", "MSG-ORDER-012", "注文をキャンセルしました。", cancelledAt));

        mockMvc.perform(post("/api/orders/order-001/cancel")
                        .header("Authorization", bearerToken("consumer-001")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value("order-001"))
                .andExpect(jsonPath("$.status").value("USER_CANCELLED"))
                .andExpect(jsonPath("$.messageId").value("MSG-ORDER-012"));

        verify(orderService).cancelOrderByConsumer("consumer-001", "order-001");
    }

    @Test
    @DisplayName("UT-REQ-004-CTL-010: should_return409_when_orderIsAcceptedByRestaurant")
    void should_return409_when_orderIsAcceptedByRestaurant() throws Exception {
        when(orderService.cancelOrderByConsumer("consumer-001", "order-001"))
                .thenThrow(new InvalidOrderStatusTransitionException("STORE_ACCEPTED", "USER_CANCELLED"));

        mockMvc.perform(post("/api/orders/order-001/cancel")
                        .header("Authorization", bearerToken("consumer-001")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"))
                .andExpect(jsonPath("$.messageId").value("MSG-ORDER-005"));

        verify(orderService).cancelOrderByConsumer("consumer-001", "order-001");
    }

    private String bearerToken(String userId) {
        String payload = "{\"sub\":\"" + userId + "\"}";
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return "Bearer eyJhbGciOiJSUzI1NiJ9." + encodedPayload + ".signature";
    }
}