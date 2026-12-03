package com.nttdata.eats.inquiryai.common.api;

import com.nttdata.eats.inquiryai.ai.exception.AiInquiryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.UUID;

/**
 * 共通例外ハンドラー。
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(AiInquiryException.class)
    public ResponseEntity<ErrorResponse> handleAiInquiry(AiInquiryException ex) {
        String traceId = UUID.randomUUID().toString();
        log.warn("AI問合せ例外: messageId={}, traceId={}", ex.getMessageId(), traceId, ex);
        HttpStatus status = switch (ex.getErrorType()) {
            case PROHIBITED_INPUT -> HttpStatus.BAD_REQUEST;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status)
                .body(new ErrorResponse(ex.getMessageId(), ex.getMessage(), traceId));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String traceId = UUID.randomUUID().toString();
        log.warn("入力バリデーションエラー: traceId={}", traceId);
        return ResponseEntity.badRequest()
            .body(new ErrorResponse("MSG-AI-002", "入力内容を確認してください。", traceId));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        String traceId = UUID.randomUUID().toString();
        log.error("予期しない例外: traceId={}", traceId, ex);
        return ResponseEntity.internalServerError()
                .body(new ErrorResponse("MSG-AI-001", "申し訳ございません。現在サポート対応中です。", traceId));
    }
}
