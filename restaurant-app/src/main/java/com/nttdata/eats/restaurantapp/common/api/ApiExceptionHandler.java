package com.nttdata.eats.restaurantapp.common.api;

import com.nttdata.eats.restaurantapp.restaurant.exception.RestaurantOperationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.UUID;

/**
 * 共通例外ハンドラー。
 * TODO: REQ-005 MSG-REST-001（承諾）, MSG-ORDER-005（状態不整合）
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(RestaurantOperationException.class)
    public ResponseEntity<ErrorResponse> handleRestaurantOperation(RestaurantOperationException ex) {
        String traceId = UUID.randomUUID().toString();
        log.warn("飲食店操作例外: messageId={}, traceId={}", ex.getMessageId(), traceId, ex);
        return ResponseEntity.status(ex.getHttpStatus())
                .body(new ErrorResponse(ex.getMessageId(), ex.getMessage(), traceId));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        String traceId = UUID.randomUUID().toString();
        log.error("予期しない例外: traceId={}", traceId, ex);
        return ResponseEntity.internalServerError()
                .body(new ErrorResponse("MSG-ORDER-005", "システムエラーが発生しました。", traceId));
    }
}
