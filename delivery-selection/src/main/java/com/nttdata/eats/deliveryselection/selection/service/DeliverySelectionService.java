package com.nttdata.eats.deliveryselection.selection.service;

import com.nttdata.eats.deliveryselection.sqs.DeliverySelectionMessage;

/**
 * 配達員選定サービスインターフェース。
 * TODO: REQ-004 SQS メッセージを受信して配達員を選定する
 * TODO: REQ-005 配達員の承認応答を処理する
 */
public interface DeliverySelectionService {

    /** SQS から受信したメッセージを処理して配達員を選定する。 */
    SelectionResult processSelectionRequest(DeliverySelectionMessage message);

    enum SelectionResult {
        COMPLETED,
        NO_CANDIDATE
    }
}
