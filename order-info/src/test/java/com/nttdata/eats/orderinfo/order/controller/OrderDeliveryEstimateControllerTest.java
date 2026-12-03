package com.nttdata.eats.orderinfo.order.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nttdata.eats.orderinfo.common.api.ApiExceptionHandler;
import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryRequest;
import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryResponse;
import com.nttdata.eats.orderinfo.order.exception.DeliveryEstimateInputException;
import com.nttdata.eats.orderinfo.order.service.DeliveryTimeService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * OrderController 単体テスト。
 * テスト対象: POST /api/orders/delivery-estimate エンドポイント
 */
@ExtendWith(MockitoExtension.class)
class OrderDeliveryEstimateControllerTest {

    @Mock
    private DeliveryTimeService deliveryTimeService;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        OrderController controller = new OrderController(null, deliveryTimeService, null);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
    }

    /**
     * TC-201: 正常系 - POST /api/orders/delivery-estimate で予測結果を返却
     */
    @Test
    @WithMockUser(username = "user-001")
    void testEstimateDelivery_Success() throws Exception {
        // Arrange
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
                "rest-001",
                List.of(
                        new EstimateDeliveryRequest.ItemRequest("prod-001", 1),
                        new EstimateDeliveryRequest.ItemRequest("prod-002", 2)
                ),
                "android",
                true,
                100.0,
                LocalDateTime.of(2026, 7, 31, 12, 0, 0)
        );

        EstimateDeliveryResponse mockResponse = new EstimateDeliveryResponse(32, false, null);
        when(deliveryTimeService.estimate(any(EstimateDeliveryRequest.class)))
                .thenReturn(mockResponse);

        // Act & Assert
        mockMvc.perform(post("/api/orders/delivery-estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimatedDeliveryMinutes", is(32)))
                .andExpect(jsonPath("$.fallbackUsed", is(false)))
                .andExpect(jsonPath("$.messageId").doesNotExist());
    }

    /**
     * TC-202: 異常系 - storeId が空でリクエストを送信
     */
    @Test
    @WithMockUser(username = "user-001")
    void testEstimateDelivery_EmptyStoreId() throws Exception {
        // Arrange
        String requestBody = "{"
                + "  \"storeId\": \"\","
                + "  \"items\": [{\"productId\": \"prod-001\", \"quantity\": 1}],"
                + "  \"deviceType\": \"pc\""
                + "}";

        // Act & Assert - storeId が空なので 400 Bad Request かつ MSG-ORDER-001 を期待
        mockMvc.perform(post("/api/orders/delivery-estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageId", is("MSG-ORDER-001")));
    }

    /**
     * TC-203: 異常系 - items が空でリクエストを送信
     */
    @Test
    @WithMockUser(username = "user-001")
    void testEstimateDelivery_EmptyItems() throws Exception {
        // Arrange
        String requestBody = "{"
                + "  \"storeId\": \"rest-001\","
                + "  \"items\": [],"
                + "  \"deviceType\": \"pc\""
                + "}";

        // Act & Assert
        mockMvc.perform(post("/api/orders/delivery-estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageId", is("MSG-ORDER-001")));
    }

    /**
     * TC-204: 異常系 - SageMaker 失敗でフォールバック
     */
    @Test
    @WithMockUser(username = "user-001")
    void testEstimateDelivery_SageMakerFailure() throws Exception {
        // Arrange
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
                "rest-001",
                List.of(new EstimateDeliveryRequest.ItemRequest("prod-001", 1)),
                "pc",
                false,
                null,
                null
        );

        EstimateDeliveryResponse mockResponse = new EstimateDeliveryResponse(45, true, null);
        when(deliveryTimeService.estimate(any(EstimateDeliveryRequest.class)))
                .thenReturn(mockResponse);

        // Act & Assert
        mockMvc.perform(post("/api/orders/delivery-estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimatedDeliveryMinutes", is(45)))
                .andExpect(jsonPath("$.fallbackUsed", is(true)))
                .andExpect(jsonPath("$.messageId").doesNotExist());
    }

    /**
     * TC-205: 異常系 - リクエストボディが不正な JSON
     */
    @Test
    @WithMockUser(username = "user-001")
    void testEstimateDelivery_InvalidJson() throws Exception {
        // Arrange & Act & Assert
        mockMvc.perform(post("/api/orders/delivery-estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid json}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageId", is("MSG-ORDER-001")));
    }

    /**
     * TC-206: 異常系 - storeId が null
     */
    @Test
    @WithMockUser(username = "user-001")
    void testEstimateDelivery_NullStoreId() throws Exception {
        // Arrange
        String requestBody = "{"
                + "  \"items\": [{\"productId\": \"prod-001\", \"quantity\": 1}]"
                + "}";

        // Act & Assert
        mockMvc.perform(post("/api/orders/delivery-estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageId", is("MSG-ORDER-001")));
    }

    /**
     * TC-207: 異常系 - items[].quantity が 0（nested validation 橋わり - @Positive 違反）
     */
    @Test
    @WithMockUser(username = "user-001")
    void testEstimateDelivery_ZeroQuantity() throws Exception {
        String requestBody = "{"
                + "  \"storeId\": \"rest-001\","
                + "  \"items\": [{\"productId\": \"prod-001\", \"quantity\": 0}],"
                + "  \"deviceType\": \"pc\""
                + "}";

        mockMvc.perform(post("/api/orders/delivery-estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageId", is("MSG-ORDER-001")));
    }

        /** TC-208: 異常系 - paymentMethodがモデル契約外。 */
        @Test
        @WithMockUser(username = "user-001")
        void testEstimateDelivery_InvalidPaymentMethod() throws Exception {
                String requestBody = "{"
                                + "  \"storeId\": \"rest-001\","
                                + "  \"items\": [{\"productId\": \"prod-001\", \"quantity\": 1}],"
                                + "  \"paymentMethod\": \"bank_transfer\""
                                + "}";

                mockMvc.perform(post("/api/orders/delivery-estimate")
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(requestBody))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.messageId", is("MSG-ORDER-001")));
        }

                    /** TC-209: 商品不存在などの業務入力不備は400。 */
                    @Test
                    @WithMockUser(username = "user-001")
                    void testEstimateDelivery_ProductInputError() throws Exception {
                        doThrow(new DeliveryEstimateInputException("商品情報が見つかりません"))
                                .when(deliveryTimeService).estimate(any(EstimateDeliveryRequest.class));

                        mockMvc.perform(post("/api/orders/delivery-estimate")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"storeId\":\"rest-001\",\"items\":[{\"productId\":\"missing\",\"quantity\":1}]}"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.messageId", is("MSG-ORDER-001")));
                    }

                    /** TC-210: DB参照障害は500。 */
                    @Test
                    @WithMockUser(username = "user-001")
                    void testEstimateDelivery_DatabaseFailure() throws Exception {
                        doThrow(new RuntimeException("database unavailable"))
                                .when(deliveryTimeService).estimate(any(EstimateDeliveryRequest.class));

                        mockMvc.perform(post("/api/orders/delivery-estimate")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"storeId\":\"rest-001\",\"items\":[{\"productId\":\"prod-001\",\"quantity\":1}]}"))
                                .andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.messageId", is("MSG-SYSTEM-999")));
                    }
}
