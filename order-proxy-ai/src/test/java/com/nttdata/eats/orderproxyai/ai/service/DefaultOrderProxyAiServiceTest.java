package com.nttdata.eats.orderproxyai.ai.service;

import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyRequest;
import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyResponse;
import com.nttdata.eats.orderproxyai.ai.exception.AiOrderException;
import com.nttdata.eats.orderproxyai.bedrock.BedrockClient;
import com.nttdata.eats.orderproxyai.catalog.RdsCatalogReadClient;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefaultOrderProxyAiServiceTest {

    @Mock
    private BedrockClient bedrockClient;

    @Mock
    private InputGuardService inputGuardService;

    @Mock
    private RdsCatalogReadClient rdsCatalogReadClient;

    private DefaultOrderProxyAiService service;

    @BeforeEach
    void setUp() {
      service = new DefaultOrderProxyAiService(bedrockClient, inputGuardService, rdsCatalogReadClient);
      lenient().when(rdsCatalogReadClient.findActiveMenus(anyString(), anyInt())).thenReturn(List.of(catalogItem()));
    }

    @Test
    void should_generateCandidates_when_bedrockReturnsValidJson() {
        when(inputGuardService.isProhibited(anyString())).thenReturn(false);
        when(bedrockClient.invoke(contains("料理意図"))).thenReturn("{\"intent\":\"ラーメン\"}");
        when(bedrockClient.invoke(contains("注文候補"))).thenReturn("""
                ```json
                {
                  "candidates": [
                    {
                      "candidateId": "CAND-1",
                      "menuId": "PROD-1",
                      "menuName": "豚骨ラーメン",
                      "quantity": 2,
                      "unitPrice": 850,
                      "estimatedSubtotal": 1700,
                      "restaurantId": "REST-1",
                      "restaurantName": "博多とんこつ",
                      "restaurantAddress": "渋谷区1-1-1",
                      "estimatedTotalPrice": 1850
                    }
                  ]
                }
                ```
                """);

        OrderProxyResponse response = service.generateCandidates(new OrderProxyRequest("ラーメンが食べたい"));

        assertEquals("MSG-AIO-003", response.messageId());
        assertEquals("success", response.status());
        assertEquals(1, response.candidates().size());
        assertEquals("豚骨ラーメン", response.candidates().getFirst().menuName());
        assertEquals("配達予定時間は注文確定後に確定します。", response.note());
        assertTrue(response.timestamp() != null && !response.timestamp().isBlank());
    }

    @Test
    void should_throwProhibitedInput_when_inputContainsForbiddenInfo() {
        when(inputGuardService.isProhibited(anyString())).thenReturn(true);

        AiOrderException ex = assertThrows(
                AiOrderException.class,
                () -> service.generateCandidates(new OrderProxyRequest("password を使って注文")));

        assertEquals(AiOrderException.ErrorType.PROHIBITED_INPUT, ex.getErrorType());
        assertEquals("MSG-AIO-001", ex.getMessageId());
    }

    @Test
    void should_throwMenuNotFound_when_candidatesAreEmpty() {
        when(inputGuardService.isProhibited(anyString())).thenReturn(false);
        when(bedrockClient.invoke(contains("料理意図"))).thenReturn("{\"intent\":\"パスタ\"}");
        when(bedrockClient.invoke(contains("注文候補"))).thenReturn("{\"candidates\":[]}");

        AiOrderException ex = assertThrows(
                AiOrderException.class,
                () -> service.generateCandidates(new OrderProxyRequest("パスタが食べたい")));

        assertEquals(AiOrderException.ErrorType.MENU_NOT_FOUND, ex.getErrorType());
        assertEquals("MSG-AIO-002", ex.getMessageId());
    }

      @Test
      @DisplayName("UT-REQ-009-AI-SVC-005: should stop candidate generation when catalog is empty")
      void should_throwMenuNotFound_withoutCallingCandidateGeneration_when_catalogIsEmpty() {
        when(inputGuardService.isProhibited(anyString())).thenReturn(false);
        when(bedrockClient.invoke(contains("料理意図"))).thenReturn("{\"intent\":\"パスタ\"}");
        when(rdsCatalogReadClient.findActiveMenus(anyString(), anyInt())).thenReturn(List.of());

        AiOrderException ex = assertThrows(
            AiOrderException.class,
            () -> service.generateCandidates(new OrderProxyRequest("パスタが食べたい")));

        assertEquals(AiOrderException.ErrorType.MENU_NOT_FOUND, ex.getErrorType());
        verify(bedrockClient, never()).invoke(contains("注文候補"));
      }

      @Test
      @DisplayName("UT-REQ-009-AI-SVC-006: should reject candidate IDs absent from RDS catalog")
      void should_throwMenuNotFound_when_bedrockReturnsUnknownCatalogIds() {
        when(inputGuardService.isProhibited(anyString())).thenReturn(false);
        when(bedrockClient.invoke(contains("料理意図"))).thenReturn("{\"intent\":\"ラーメン\"}");
        when(bedrockClient.invoke(contains("注文候補"))).thenReturn("""
            {"candidates":[{
              "candidateId":"CAND-1","menuId":"1","menuName":"架空商品","quantity":1,
              "unitPrice":100,"restaurantId":"1","restaurantName":"架空店舗",
              "restaurantAddress":"不明","estimatedSubtotal":100,"estimatedTotalPrice":100
            }]}
            """);

        AiOrderException ex = assertThrows(
            AiOrderException.class,
            () -> service.generateCandidates(new OrderProxyRequest("ラーメンが食べたい")));

        assertEquals(AiOrderException.ErrorType.MENU_NOT_FOUND, ex.getErrorType());
      }

    @Test
    void should_throwBedrockFailure_when_bedrockInvokeFails() {
        when(inputGuardService.isProhibited(anyString())).thenReturn(false);
        when(bedrockClient.invoke(contains("料理意図"))).thenThrow(new RuntimeException("invoke failed"));

        AiOrderException ex = assertThrows(
                AiOrderException.class,
                () -> service.generateCandidates(new OrderProxyRequest("寿司が食べたい")));

        assertEquals(AiOrderException.ErrorType.BEDROCK_FAILURE, ex.getErrorType());
        assertEquals("MSG-AIO-001", ex.getMessageId());
    }

      private RdsCatalogReadClient.CatalogMenuItem catalogItem() {
        return new RdsCatalogReadClient.CatalogMenuItem(
            "PROD-1",
            "豚骨ラーメン",
            850,
            "REST-1",
            "博多とんこつ",
            "渋谷区1-1-1");
      }
}
