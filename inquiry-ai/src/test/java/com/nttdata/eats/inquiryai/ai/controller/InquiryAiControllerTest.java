package com.nttdata.eats.inquiryai.ai.controller;

import com.nttdata.eats.inquiryai.ai.dto.InquiryRequest;
import com.nttdata.eats.inquiryai.ai.dto.InquiryResponse;
import com.nttdata.eats.inquiryai.ai.exception.AiInquiryException;
import com.nttdata.eats.inquiryai.ai.service.InquiryAiService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InquiryAiController.class)
@AutoConfigureMockMvc(addFilters = false)
class InquiryAiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private InquiryAiService inquiryAiService;

    @Test
    void should_returnOk_when_requestIsValid() throws Exception {
        InquiryRequest request = new InquiryRequest(null, "注文方法を教えてください");
        when(inquiryAiService.ask(any(InquiryRequest.class), any()))
            .thenReturn(new InquiryResponse("MSG-AI-003", "注文画面から購入できます。"));

        mockMvc.perform(post("/api/inquiry-ai/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.messageId").value("MSG-AI-003"));
    }

    @Test
    void should_returnBadRequest_when_questionIsBlank() throws Exception {
        InquiryRequest request = new InquiryRequest(null, "");

        mockMvc.perform(post("/api/inquiry-ai/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.messageId").value("MSG-AI-002"));
    }

    @Test
    void should_returnBadRequest_when_questionExceeds1000() throws Exception {
        InquiryRequest request = new InquiryRequest(null, "a".repeat(1001));

        mockMvc.perform(post("/api/inquiry-ai/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.messageId").value("MSG-AI-002"));
    }

    @Test
    void should_returnBadRequest_when_serviceRejectsProhibitedInput() throws Exception {
        InquiryRequest request = new InquiryRequest(null, "password を教えて");
        when(inquiryAiService.ask(any(InquiryRequest.class), any()))
            .thenThrow(new AiInquiryException(
                AiInquiryException.ErrorType.PROHIBITED_INPUT,
                "MSG-AI-002",
                "その質問にはお答えできません。"
            ));

        mockMvc.perform(post("/api/inquiry-ai/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.messageId").value("MSG-AI-002"));
    }

    @Test
    void should_returnInternalServerError_when_serviceFails() throws Exception {
        InquiryRequest request = new InquiryRequest(null, "おすすめを教えてください");
        when(inquiryAiService.ask(any(InquiryRequest.class), any()))
            .thenThrow(new AiInquiryException(
                AiInquiryException.ErrorType.BEDROCK_FAILURE,
                "MSG-AI-001",
                "申し訳ございません。現在サポート対応中です。"
            ));

        mockMvc.perform(post("/api/inquiry-ai/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.messageId").value("MSG-AI-001"));
    }

    @Test
    void should_returnInternalServerError_when_serviceTimeouts() throws Exception {
        InquiryRequest request = new InquiryRequest(null, "配達予定を教えてください");
        when(inquiryAiService.ask(any(InquiryRequest.class), any()))
            .thenThrow(new AiInquiryException(
                AiInquiryException.ErrorType.TIMEOUT,
                "MSG-AI-001",
                "申し訳ございません。現在サポート対応中です。"
            ));

        mockMvc.perform(post("/api/inquiry-ai/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.messageId").value("MSG-AI-001"));
    }

    @Test
    void should_returnOk_when_orderIdIsProvided() throws Exception {
        InquiryRequest request = new InquiryRequest("ORD-20260729-001", "この注文の配達状況を教えてください");
        when(inquiryAiService.ask(any(InquiryRequest.class), any()))
            .thenReturn(new InquiryResponse("MSG-AI-003", "配達中です。"));

        mockMvc.perform(post("/api/inquiry-ai/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.messageId").value("MSG-AI-003"));
    }

    @Test
    void should_returnBadRequest_when_orderIdFormatIsInvalid() throws Exception {
        InquiryRequest request = new InquiryRequest("invalid-order-id", "この注文の配達状況を教えてください");

        mockMvc.perform(post("/api/inquiry-ai/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.messageId").value("MSG-AI-002"));
    }

    @Test
    void should_forwardAuthorizationHeader_toService() throws Exception {
        InquiryRequest request = new InquiryRequest("ORD-20260729-001", "この注文の配達状況を教えてください");
        String authHeader = "Bearer token-123";
        when(inquiryAiService.ask(any(InquiryRequest.class), eq(authHeader)))
            .thenReturn(new InquiryResponse("MSG-AI-003", "配達中です。"));

        mockMvc.perform(post("/api/inquiry-ai/ask")
                .header("Authorization", authHeader)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.messageId").value("MSG-AI-003"));

        verify(inquiryAiService).ask(any(InquiryRequest.class), eq(authHeader));
    }
}
