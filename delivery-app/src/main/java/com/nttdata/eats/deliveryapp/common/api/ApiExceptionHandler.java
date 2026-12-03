package com.nttdata.eats.deliveryapp.common.api;

import com.nttdata.eats.deliveryapp.delivery.exception.DeliveryOperationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.UUID;

/**
 * 共通例外ハンドラー。
 * REQ-006 配達依頼一覧・受諾時のエラーハンドリング。
 * - DeliveryOperationException: 業務例外（ハンドルされた例外）
 * - その他: 予期しない例外
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /**
     * DeliveryOperationException ハンドラー。
     * 配達操作時の業務例外を処理。
     */
    @ExceptionHandler(DeliveryOperationException.class)
    public ResponseEntity<ErrorResponse> handleDeliveryOperation(DeliveryOperationException ex) {
        String traceId = UUID.randomUUID().toString();
        log.warn("配達操作例外: messageId={}, errorType={}, traceId={}", 
            ex.getMessageId(), ex.getErrorType(), traceId);
        return ResponseEntity.status(ex.getHttpStatus())
                .body(new ErrorResponse(ex.getMessageId(), ex.getMessage(), traceId));
    }

    /**
     * 予期しない例外ハンドラー。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        String traceId = UUID.randomUUID().toString();
        log.error("予期しない例外: traceId={}", traceId, ex);
        return ResponseEntity.internalServerError()
                .body(new ErrorResponse("MSG-SYSTEM-ERROR", "システムエラーが発生しました。", traceId));
    }
}
