package com.nttdata.eats.orderinfo.common.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.nttdata.eats.orderinfo.order.exception.InvalidOrderStatusTransitionException;
import com.nttdata.eats.orderinfo.order.exception.StockShortageException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * REQ-004〜007: 注文状態遷移エラーと在庫不足エラーのメッセージ ID 契約回帰テスト。
 * HLD メッセージ定義（MSG-ORDER-002 は在庫不足専用、MSG-ORDER-005 は不正な状態遷移専用）との
 * 整合を、サービス層から独立してハンドラー単体で固定する。
 */
class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    @DisplayName("should_return409WithMsgOrder005_when_invalidOrderStatusTransitionExceptionIsThrown")
    void should_return409WithMsgOrder005_when_invalidOrderStatusTransitionExceptionIsThrown() {
        ResponseEntity<ErrorResponse> response =
                handler.handleInvalidTransition(new InvalidOrderStatusTransitionException("STORE_PENDING", "RECEIVED"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().errorCode()).isEqualTo("INVALID_STATUS_TRANSITION");
        assertThat(response.getBody().messageId()).isEqualTo("MSG-ORDER-005");
    }

    @Test
    @DisplayName("should_return409WithMsgOrder002_when_stockShortageExceptionIsThrown")
    void should_return409WithMsgOrder002_when_stockShortageExceptionIsThrown() {
        ResponseEntity<ErrorResponse> response =
                handler.handleStockShortage(new StockShortageException("在庫不足"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().errorCode()).isEqualTo("STOCK_SHORTAGE");
        assertThat(response.getBody().messageId()).isEqualTo("MSG-ORDER-002");
    }

    @Test
    @DisplayName("should_useDistinctMessageIds_when_comparingStatusTransitionAndStockShortageContracts")
    void should_useDistinctMessageIds_when_comparingStatusTransitionAndStockShortageContracts() {
        String transitionMessageId =
                handler.handleInvalidTransition(new InvalidOrderStatusTransitionException("STORE_PENDING", "RECEIVED"))
                        .getBody()
                        .messageId();
        String stockShortageMessageId =
                handler.handleStockShortage(new StockShortageException("在庫不足")).getBody().messageId();

        assertThat(transitionMessageId).isNotEqualTo(stockShortageMessageId);
    }
}
