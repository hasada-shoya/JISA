package com.nttdata.eats.orderproxyai.common.api;

import com.nttdata.eats.orderproxyai.ai.exception.AiOrderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

/**
 * 共通例外ハンドラー。
 * TODO: REQ-009 MSG-AIO-001, MSG-AIO-002 に対応
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(AiOrderException.class)
    public ResponseEntity<ErrorResponse> handleAiOrder(AiOrderException ex) {
        String timestamp = Instant.now().toString();
        log.warn("event=order_proxy_ai_error messageId={} errorType={} timestamp={} message={}",
            ex.getMessageId(), ex.getErrorType(), timestamp, ex.getMessage(), ex);
        HttpStatus status = switch (ex.getErrorType()) {
            case PROHIBITED_INPUT -> HttpStatus.BAD_REQUEST;
            case MENU_NOT_FOUND -> HttpStatus.BAD_REQUEST;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status)
            .body(new ErrorResponse(ex.getMessageId(), "error", ex.getMessage(), timestamp));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String timestamp = Instant.now().toString();
        log.warn("event=order_proxy_ai_validation_error timestamp={} reason={}",
            timestamp, ex.getMessage());
        return ResponseEntity.badRequest()
            .body(new ErrorResponse(
                "MSG-AIO-001",
                "error",
                "申し訳ございません。候補生成に失敗しました。",
                timestamp));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        String timestamp = Instant.now().toString();
        log.error("event=order_proxy_ai_unexpected_error timestamp={} message={}",
            timestamp, ex.getMessage(), ex);
        return ResponseEntity.internalServerError()
            .body(new ErrorResponse(
                "MSG-AIO-001",
                "error",
                "申し訳ございません。候補生成に失敗しました。",
                timestamp));
    }
}
