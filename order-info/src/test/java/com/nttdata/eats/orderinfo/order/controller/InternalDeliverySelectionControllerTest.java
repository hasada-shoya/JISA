package com.nttdata.eats.orderinfo.order.controller;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nttdata.eats.orderinfo.common.api.ApiExceptionHandler;
import com.nttdata.eats.orderinfo.common.security.JwtAuthenticationFilter;
import com.nttdata.eats.orderinfo.common.security.RestAuthenticationEntryPoint;
import com.nttdata.eats.orderinfo.common.security.SecurityConfig;
import com.nttdata.eats.orderinfo.order.service.OrderService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = InternalDeliverySelectionController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class, ApiExceptionHandler.class})
class InternalDeliverySelectionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OrderService orderService;

    @Test
        @DisplayName("UT-REQ-010-OI-INT-001: should_return204WithoutAuthentication_when_requestIsValid")
    void should_return204WithoutAuthentication_when_requestIsValid() throws Exception {
        mockMvc.perform(post("/internal/orders/order-001/delivery-selection/no-candidate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"selectionRequestId":"selection-001","reasonCode":"NO_ELIGIBLE_COURIER"}
                                """))
                .andExpect(status().isNoContent());

        verify(orderService).cancelDeliverySelection(
                "order-001", "selection-001", "NO_ELIGIBLE_COURIER");
    }

    @Test
        @DisplayName("UT-REQ-010-OI-INT-002: should_return400_when_selectionRequestIdIsBlank")
    void should_return400_when_selectionRequestIdIsBlank() throws Exception {
        mockMvc.perform(post("/internal/orders/order-001/delivery-selection/no-candidate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"selectionRequestId":"","reasonCode":"NO_ELIGIBLE_COURIER"}
                                """))
                .andExpect(status().isBadRequest());
    }
}