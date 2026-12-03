package com.nttdata.eats.orderproxyai.ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyResponse;
import com.nttdata.eats.orderproxyai.ai.exception.AiOrderException;
import com.nttdata.eats.orderproxyai.ai.service.OrderProxyAiService;
import com.nttdata.eats.orderproxyai.common.api.ApiExceptionHandler;
import com.nttdata.eats.orderproxyai.common.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderProxyAiController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ApiExceptionHandler.class, SecurityConfig.class})
class OrderProxyAiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private OrderProxyAiService orderProxyAiService;

    @Test
    void should_returnSuccessResponse_when_requestIsValid() throws Exception {
        OrderProxyResponse.OrderCandidate candidate = new OrderProxyResponse.OrderCandidate(
                "CAND-1",
                "PROD-1",
                "豚骨ラーメン",
                2,
                850,
                1700,
                "REST-1",
                "博多とんこつ",
                "渋谷区1-1-1",
                1850);
        OrderProxyResponse response = new OrderProxyResponse(
                "MSG-AIO-003",
                "success",
                List.of(candidate),
                "配達予定時間は注文確定後に確定します。",
                Instant.now().toString());

        when(orderProxyAiService.generateCandidates(any())).thenReturn(response);

        mockMvc.perform(post("/api/order-proxy-ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userInput\":\"ラーメンが食べたい\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value("MSG-AIO-003"))
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.candidates[0].menuName").value("豚骨ラーメン"));
    }

    @Test
    void should_returnBadRequest_when_userInputIsBlank() throws Exception {
        mockMvc.perform(post("/api/order-proxy-ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userInput\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageId").value("MSG-AIO-001"))
                .andExpect(jsonPath("$.status").value("error"));
    }

    @Test
    void should_returnBadRequest_when_serviceReturnsNoCandidates() throws Exception {
        when(orderProxyAiService.generateCandidates(any())).thenThrow(
                new AiOrderException(
                        AiOrderException.ErrorType.MENU_NOT_FOUND,
                        "MSG-AIO-002",
                        "該当するメニューが見つかりませんでした。"));

        mockMvc.perform(post("/api/order-proxy-ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userInput\":\"未知の料理\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageId").value("MSG-AIO-002"))
                .andExpect(jsonPath("$.status").value("error"));
    }

    @Test
    void should_returnInternalServerError_when_serviceFails() throws Exception {
        when(orderProxyAiService.generateCandidates(any())).thenThrow(
                new AiOrderException(
                        AiOrderException.ErrorType.BEDROCK_FAILURE,
                        "MSG-AIO-001",
                        "申し訳ございません。候補生成に失敗しました。"));

        mockMvc.perform(post("/api/order-proxy-ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userInput\":\"カレー\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.messageId").value("MSG-AIO-001"))
                .andExpect(jsonPath("$.status").value("error"));
    }
}
