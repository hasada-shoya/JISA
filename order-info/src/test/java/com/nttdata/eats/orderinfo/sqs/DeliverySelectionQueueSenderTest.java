package com.nttdata.eats.orderinfo.sqs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

/**
 * DeliverySelectionQueueSender 単体テスト。
 */
@ExtendWith(MockitoExtension.class)
class DeliverySelectionQueueSenderTest {

    @Mock
    private SqsClient sqsClient;

    @Mock
    private DeliverySelectionOutboxRepository outboxRepository;

    private DeliverySelectionQueueSender target;

    @BeforeEach
    void setUp() throws Exception {
        target = new DeliverySelectionQueueSender(
                "ap-northeast-1",
            "http://localhost:4566/000000000000/test-delivery-selection.fifo",
            outboxRepository);
        // SqsClient をモックに差し替える
        Field sqsField = DeliverySelectionQueueSender.class.getDeclaredField("sqsClient");
        sqsField.setAccessible(true);
        sqsField.set(target, sqsClient);
    }

    /**
    * UT-REQ-010-OI-SQS-001: 正常なメッセージを登録した場合、
    * PENDINGのOutbox行が保存されること。
     */
    @Test
    @DisplayName("UT-REQ-010-OI-SQS-001: should_savePendingOutbox_when_send")
    void testSend_Success_OutboxSaved() {
        DeliverySelectionMessage message = buildMessage("order-001", "req-001");
        target.send(message);

        ArgumentCaptor<DeliverySelectionOutboxEntity> eventCaptor =
                ArgumentCaptor.forClass(DeliverySelectionOutboxEntity.class);
        verify(outboxRepository).save(eventCaptor.capture());
        DeliverySelectionOutboxEntity event = eventCaptor.getValue();
        assertThat(event.getOrderId()).isEqualTo("order-001");
        assertThat(event.getSelectionRequestId()).isEqualTo("req-001");
        assertThat(event.getStatus()).isEqualTo("PENDING");
        assertThat(event.getAttemptCount()).isZero();
        verifyNoInteractions(sqsClient);
    }

    @Test
    @DisplayName("UT-REQ-010-OI-SQS-002: should_publish_with_groupIdAndDeduplicationId")
    void testPublish_Success_MessageSent() {
        when(sqsClient.sendMessage(any(SendMessageRequest.class)))
                .thenReturn(SendMessageResponse.builder().messageId("msg-001").build());

        target.publish(buildOutbox("order-001", "req-001"));

        ArgumentCaptor<SendMessageRequest> reqCaptor = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqsClient).sendMessage(reqCaptor.capture());
        SendMessageRequest req = reqCaptor.getValue();
        assertThat(req.messageGroupId()).isEqualTo("order-001");
        assertThat(req.messageDeduplicationId()).isEqualTo("req-001");
    }

    /**
    * UT-REQ-010-OI-SQS-003: SqsClient が例外をスローした場合、
     * RuntimeException がスローされること。
     */
    @Test
    @DisplayName("UT-REQ-010-OI-SQS-003: should_throwRuntimeException_when_sqsClientThrows")
    void testPublish_Failure_SqsClientThrows() {
        when(sqsClient.sendMessage(any(SendMessageRequest.class)))
                .thenThrow(new RuntimeException("SQS接続エラー"));

        assertThatThrownBy(() -> target.publish(buildOutbox("order-002", "req-002")))
                .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("SQS接続エラー");
    }

    // --------- ヘルパー ---------

    private DeliverySelectionMessage buildMessage(String orderId, String requestId) {
        return new DeliverySelectionMessage(
                orderId, requestId,
                "東京都渋谷区1-1-1", 35.658, 139.701,
                "東京都新宿区2-2-2", 35.689, 139.692,
                List.of(new DeliverySelectionMessage.OrderItem("P-001", "ラーメン", 1)),
                "2026-07-31T10:00:00");
    }

    private DeliverySelectionOutboxEntity buildOutbox(String orderId, String requestId) {
        DeliverySelectionOutboxEntity event = new DeliverySelectionOutboxEntity();
        event.setOrderId(orderId);
        event.setSelectionRequestId(requestId);
        event.setPayload("{}");
        return event;
    }
}
