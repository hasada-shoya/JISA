package com.nttdata.eats.orderinfo.common.api;

import com.nttdata.eats.orderinfo.order.exception.DuplicateSubmissionException;
import com.nttdata.eats.orderinfo.order.exception.DeliveryEstimateInputException;
import com.nttdata.eats.orderinfo.order.exception.IdempotencyKeyValidationException;
import com.nttdata.eats.orderinfo.order.exception.InvalidOrderStatusTransitionException;
import com.nttdata.eats.orderinfo.order.exception.OrderAccessForbiddenException;
import com.nttdata.eats.orderinfo.order.exception.OrderCreateException;
import com.nttdata.eats.orderinfo.order.exception.OrderNotFoundException;
import com.nttdata.eats.orderinfo.order.exception.MultiStoreOrderException;
import com.nttdata.eats.orderinfo.order.exception.StockShortageException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * order-info サービス共通例外ハンドラー。
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleOrderNotFound(OrderNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(error(404, "ORDER_NOT_FOUND", "MSG-ORDER-004", ex.getMessage()));
    }

    @ExceptionHandler(InvalidOrderStatusTransitionException.class)
    public ResponseEntity<ErrorResponse> handleInvalidTransition(InvalidOrderStatusTransitionException ex) {
        log.warn("注文ステータス遷移エラー: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(error(
                409,
                "INVALID_STATUS_TRANSITION",
                "MSG-ORDER-005",
                "現在の状態ではこの操作を実行できません。"));
    }

    @ExceptionHandler(OrderAccessForbiddenException.class)
    public ResponseEntity<ErrorResponse> handleForbidden(OrderAccessForbiddenException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(error(403, "ORDER_ACCESS_FORBIDDEN", "MSG-AUTH-003", ex.getMessage()));
    }

    @ExceptionHandler(DuplicateSubmissionException.class)
    public ResponseEntity<ErrorResponse> handleDuplicate(DuplicateSubmissionException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(error(409, "DUPLICATE_SUBMISSION", "MSG-AIO-003", ex.getMessage()));
    }

    @ExceptionHandler(DeliveryEstimateInputException.class)
    public ResponseEntity<ErrorResponse> handleDeliveryEstimateInput(DeliveryEstimateInputException ex) {
        return ResponseEntity.badRequest()
                .body(error(400, "VALIDATION_ERROR", "MSG-ORDER-001", ex.getMessage()));
    }

    @ExceptionHandler(StockShortageException.class)
    public ResponseEntity<ErrorResponse> handleStockShortage(StockShortageException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(error(409, "STOCK_SHORTAGE", "MSG-ORDER-002", ex.getMessage()));
    }

    @ExceptionHandler(MultiStoreOrderException.class)
    public ResponseEntity<ErrorResponse> handleMultiStoreOrder(MultiStoreOrderException ex) {
        return ResponseEntity.badRequest()
                .body(error(400, "VALIDATION_ERROR", "MSG-ORDER-010", ex.getMessage()));
    }

    @ExceptionHandler(IdempotencyKeyValidationException.class)
    public ResponseEntity<ErrorResponse> handleIdempotencyKeyValidation(IdempotencyKeyValidationException ex) {
        return ResponseEntity.badRequest()
                .body(error(400, "VALIDATION_ERROR", "MSG-ORDER-001", ex.getMessage()));
    }

    // @ExceptionHandler(OrderCreateException.class)
    // public ResponseEntity<ErrorResponse> handleOrderCreate(OrderCreateException ex) {
    //     log.error("注文登録失敗: {}", ex.getMessage(), ex);
    //     return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
    //             .body(error(500, "ORDER_CREATE_FAILED", "MSG-ORDER-006", ex.getMessage()));
    // }

    @ExceptionHandler(OrderCreateException.class)
    public ResponseEntity<ErrorResponse> handleOrderCreate(OrderCreateException ex) {

        return ResponseEntity.badRequest()
            .body(error(400, "ORDER_CREATE_FAILED", "MSG-ORDER-006", ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("入力値を確認してください。");
        return ResponseEntity.badRequest()
                .body(error(400, "VALIDATION_ERROR", "MSG-ORDER-001", detail));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleMessageNotReadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(error(400, "VALIDATION_ERROR", "MSG-ORDER-001", "リクエストの形式が不正です。"));
    }

    @ExceptionHandler(UnsupportedOperationException.class)
    public ResponseEntity<ErrorResponse> handleNotImplemented(UnsupportedOperationException ex) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(error(501, "NOT_IMPLEMENTED", "MSG-SYSTEM-002", ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneral(Exception ex) {
        log.error("予期しない例外が発生しました: {}", ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(error(500, "INTERNAL_ERROR", "MSG-SYSTEM-999", "予期しないエラーが発生しました。"));
    }

    private ErrorResponse error(int status, String errorCode, String messageId, String message) {
        return new ErrorResponse(status, errorCode, messageId, message, UUID.randomUUID().toString());
    }
}
