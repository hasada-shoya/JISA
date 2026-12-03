package com.nttdata.eats.orderinfo.common.api;

/**
 * API エラーレスポンス形式。
 *
 * @param status    HTTP ステータスコード
 * @param errorCode エラーコード文字列
 * @param messageId メッセージ ID（画面表示用）
 * @param message   エラー詳細メッセージ
 * @param traceId   トレース ID
 */
public record ErrorResponse(
        int status,
        String errorCode,
        String messageId,
        String message,
        String traceId) {
}
