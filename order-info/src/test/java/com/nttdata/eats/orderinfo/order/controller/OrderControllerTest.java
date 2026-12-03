package com.nttdata.eats.orderinfo.order.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.nullable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nttdata.eats.orderinfo.common.api.ApiExceptionHandler;
import com.nttdata.eats.orderinfo.common.security.JwtAuthenticationFilter;
import com.nttdata.eats.orderinfo.common.security.RestAuthenticationEntryPoint;
import com.nttdata.eats.orderinfo.common.security.SecurityConfig;
import com.nttdata.eats.orderinfo.order.dto.CreateOrderResponse;
import com.nttdata.eats.orderinfo.order.dto.OrderStatusResponse;
import com.nttdata.eats.orderinfo.order.exception.DuplicateSubmissionException;
import com.nttdata.eats.orderinfo.order.exception.IdempotencyKeyValidationException;
import com.nttdata.eats.orderinfo.order.exception.InvalidOrderStatusTransitionException;
import com.nttdata.eats.orderinfo.order.exception.OrderAccessForbiddenException;
import com.nttdata.eats.orderinfo.order.exception.OrderNotFoundException;
import com.nttdata.eats.orderinfo.order.exception.StockShortageException;
import com.nttdata.eats.orderinfo.order.service.DeliveryTimeService;
import com.nttdata.eats.orderinfo.order.service.OrderService;
import java.nio.charset.StandardCharsets;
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
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OrderService orderService;

    @MockBean
    private DeliveryTimeService deliveryTimeService;

    @MockBean
    private com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository;

    @Test
    @DisplayName("REQ-004: should_return200_when_getOrderStatusSucceeds")
    void should_return200_when_getOrderStatusSucceeds() throws Exception {
        when(orderService.getOrderStatus(eq("consumer-001"), eq("order-001")))
                .thenReturn(new OrderStatusResponse(
                        "order-001",
                        "DELIVERED",
                        "restaurant-001",
                        false,
                        java.util.List.of(new OrderStatusResponse.StatusTimelineEntry(
                                "DELIVERED",
                                java.time.LocalDateTime.parse("2026-07-31T10:40:00"))),
                        "courier-001",
                        null,
                        "東京都渋谷区1-1-1",
                        "CREDIT_CARD",
                        30,
                        "デモ店舗",
                        "restaurant01@example.com",
                        "courier01@example.com",
                        java.util.List.of(),
                        java.util.List.of()));

        mockMvc.perform(get("/api/orders/order-001").header("Authorization", bearerToken("consumer-001")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value("order-001"))
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.restaurantId").value("restaurant-001"))
                .andExpect(jsonPath("$.cancelable").value(false))
                .andExpect(jsonPath("$.statusTimeline[0].status").value("DELIVERED"))
                .andExpect(jsonPath("$.selectedCourierUserId").value("courier-001"));
    }

    @Test
    @DisplayName("REQ-004: should_return401_when_authorizationHeaderIsMissing")
    void should_return401_when_authorizationHeaderIsMissing() throws Exception {
        mockMvc.perform(get("/api/orders/order-001"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.messageId").value("MSG-AUTH-002"))
                .andExpect(jsonPath("$.message").value("ログインしてください。"));
    }

        @Test
        @DisplayName("REQ-001: should_return204_when_loginSuccessIsRecorded")
        void should_return204_when_loginSuccessIsRecorded() throws Exception {
                mockMvc.perform(post("/api/orders/auth-events")
                                                .header("Authorization", bearerToken("consumer-001")))
                                .andExpect(status().isNoContent());
        }

    @Test
    @DisplayName("REQ-004: should_return404_when_orderDoesNotExist")
    void should_return404_when_orderDoesNotExist() throws Exception {
        when(orderService.getOrderStatus(eq("consumer-001"), eq("order-404")))
                .thenThrow(new OrderNotFoundException("order-404"));

        mockMvc.perform(get("/api/orders/order-404").header("Authorization", bearerToken("consumer-001")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.messageId").value("MSG-ORDER-004"));
    }

    @Test
    @DisplayName("REQ-004: should_return403_when_orderBelongsToOtherUser")
    void should_return403_when_orderBelongsToOtherUser() throws Exception {
        when(orderService.getOrderStatus(eq("consumer-001"), eq("order-403")))
                .thenThrow(new OrderAccessForbiddenException("order-403"));

        mockMvc.perform(get("/api/orders/order-403").header("Authorization", bearerToken("consumer-001")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.messageId").value("MSG-AUTH-003"));
    }

    @Test
    @DisplayName("REQ-007: should_returnInvalidStateContract_when_receiveTransitionIsInvalid")
    void should_returnInvalidStateContract_when_receiveTransitionIsInvalid() throws Exception {
        when(orderService.receiveComplete(eq("consumer-001"), eq("order-001")))
                .thenThrow(new InvalidOrderStatusTransitionException("STORE_PENDING", "RECEIVED"));

        mockMvc.perform(post("/api/orders/order-001/receive-complete")
                        .header("Authorization", bearerToken("consumer-001")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"))
                .andExpect(jsonPath("$.messageId").value("MSG-ORDER-005"))
                .andExpect(jsonPath("$.message").value("現在の状態ではこの操作を実行できません。"));
    }

    @Test
    @DisplayName("REQ-002: should_return201_when_createOrderSucceeds")
    void should_return201_when_createOrderSucceeds() throws Exception {
        when(orderService.createOrder(eq("consumer-001"), any(),nullable(String.class)))
                                .thenReturn(new CreateOrderResponse("order-001", "STORE_PENDING"));

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearerToken("consumer-001"))
                        .contentType("application/json")
                        .content("{" +
                                "\"storeId\":\"store-001\"," +
                                "\"paymentMethod\":\"credit_card\"," +
                                "\"predictedDeliveryMinutes\":30," +
                                "\"items\":[{\"productId\":\"prod-001\",\"quantity\":1}]" +
                                "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value("order-001"))
                .andExpect(jsonPath("$.orderStatus").value("STORE_PENDING"));
    }

    @Test
    @DisplayName("REQ-002: should_return400_when_createOrderValidationFails")
    void should_return400_when_createOrderValidationFails() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearerToken("consumer-001"))
                        .contentType("application/json")
                        .content("{" +
                                "\"storeId\":\"\"," +
                                "\"paymentMethod\":\"credit_card\"," +
                                "\"predictedDeliveryMinutes\":30," +
                                "\"items\":[{\"productId\":\"prod-001\",\"quantity\":1}]" +
                                "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("REQ-002: should_return409_when_duplicateSubmissionDetected")
    void should_return409_when_duplicateSubmissionDetected() throws Exception {
        when(orderService.createOrder(eq("consumer-001"), any(),nullable(String.class)))
                .thenThrow(new DuplicateSubmissionException("二重送信が検知されました。"));

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearerToken("consumer-001"))
                        .contentType("application/json")
                        .content("{" +
                                "\"storeId\":\"store-001\"," +
                                "\"paymentMethod\":\"credit_card\"," +
                                "\"predictedDeliveryMinutes\":30," +
                                "\"items\":[{\"productId\":\"prod-001\",\"quantity\":1}]" +
                                "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.messageId").value("MSG-AIO-003"));
    }

    @Test
    @DisplayName("REQ-002: should_return409_when_stockShortageDetected")
    void should_return409_when_stockShortageDetected() throws Exception {
        when(orderService.createOrder(eq("consumer-001"), any(),nullable(String.class)))
                .thenThrow(new StockShortageException("在庫不足"));

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearerToken("consumer-001"))
                        .contentType("application/json")
                        .content("{" +
                                "\"storeId\":\"store-001\"," +
                                "\"paymentMethod\":\"credit_card\"," +
                                "\"predictedDeliveryMinutes\":30," +
                                "\"items\":[{\"productId\":\"prod-001\",\"quantity\":1}]" +
                                "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("STOCK_SHORTAGE"))
                .andExpect(jsonPath("$.messageId").value("MSG-ORDER-002"));
    }

    @Test
        @DisplayName("UT-REQ-010-OI-CTL-001: should_return202_when_restaurantAcceptSucceeds")
    void should_return202_when_restaurantAcceptSucceeds() throws Exception {
        mockMvc.perform(post("/api/orders/order-001/restaurant-accept")
                        .header("Authorization", bearerToken("restaurant-001", "restaurant")))
                .andExpect(status().isAccepted());

        verify(orderService).acceptOrderFromRestaurant("restaurant-001", "order-001");
    }

    @Test
        @DisplayName("UT-REQ-010-OI-CTL-002: should_return403_when_restaurantAcceptForbidden")
    void should_return403_when_restaurantAcceptForbidden() throws Exception {
        doThrow(new OrderAccessForbiddenException("order-001"))
                .when(orderService).acceptOrderFromRestaurant("restaurant-001", "order-001");

        mockMvc.perform(post("/api/orders/order-001/restaurant-accept")
                                                .header("Authorization", bearerToken("restaurant-001", "restaurant")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.messageId").value("MSG-AUTH-003"));
    }

        @Test
        @DisplayName("UT-REQ-010-OI-CTL-003: should_return403_when_consumerAcceptsOrder")
        void should_return403_when_consumerAcceptsOrder() throws Exception {
                mockMvc.perform(post("/api/orders/order-001/restaurant-accept")
                                                .header("Authorization", bearerToken("consumer-001", "consumer")))
                                .andExpect(status().isForbidden());
        }

    private String bearerToken(String userId) throws Exception {
        String payload = "{\"sub\":\"" + userId + "\"}";
                return encodeBearerToken(payload);
        }

        private String bearerToken(String userId, String group) throws Exception {
                String payload = "{\"sub\":\"" + userId + "\",\"cognito:groups\":[\"" + group + "\"]}";
                return encodeBearerToken(payload);
        }

        private String encodeBearerToken(String payload) throws Exception {
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return "Bearer eyJhbGciOiJSUzI1NiJ9." + encodedPayload + ".signature";
    }
}