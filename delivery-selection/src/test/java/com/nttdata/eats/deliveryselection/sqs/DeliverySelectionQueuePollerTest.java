package com.nttdata.eats.deliveryselection.sqs;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.deliveryselection.internal.OrderInfoInternalClient;
import com.nttdata.eats.deliveryselection.selection.service.DeliverySelectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.*;

import java.lang.reflect.Field;
import java.util.List;

/**
 * DeliverySelectionQueuePoller 単体テスト。
 * SqsClient をモック化して processMessage() の振る舞いを検証する。
 */
@ExtendWith(MockitoExtension.class)
class DeliverySelectionQueuePollerTest {

    @Mock
    private SqsClient sqsClient;

    @Mock
    private DeliverySelectionService deliverySelectionService;

        @Mock
        private OrderInfoInternalClient orderInfoInternalClient;

    private DeliverySelectionQueuePoller target;

    @BeforeEach
    void setUp() throws Exception {
        // コンストラクタは SqsClient を内部で生成するため、リフレクションでモックを注入する
        target = new DeliverySelectionQueuePoller(
                "ap-northeast-1",
                "http://localhost:4566/000000000000/test.fifo",
                deliverySelectionService,
                orderInfoInternalClient);
        // sqsClient フィールドをモックに差し替える
        Field sqsField = DeliverySelectionQueuePoller.class.getDeclaredField("sqsClient");
        sqsField.setAccessible(true);
        sqsField.set(target, sqsClient);
        lenient().when(deliverySelectionService.processSelectionRequest(any()))
                .thenReturn(DeliverySelectionService.SelectionResult.COMPLETED);
    }

    /**
     * UT-REQ-010-DS-POLL-001: SQS からメッセージを受信した場合、
     * deliverySelectionService.processSelectionRequest() が呼ばれ、
     * メッセージが削除されること。
     */
    @Test
    @DisplayName("UT-REQ-010-DS-POLL-001: should_processAndDeleteMessage_when_messageReceived")
    void testPoll_Success_ProcessAndDelete() throws Exception {
        DeliverySelectionMessage payload = new DeliverySelectionMessage(
                "order-001", "req-001",
                "東京都渋谷区1-1-1", 35.658, 139.701,
                "東京都新宿区2-2-2", 35.689, 139.692,
                List.of(new DeliverySelectionMessage.OrderItem("P-001", "ラーメン", 1)),
                "2026-07-31T10:00:00");

        String body = new ObjectMapper().writeValueAsString(payload);
        Message sqsMsg = Message.builder().body(body).receiptHandle("rh-001").build();

        ReceiveMessageResponse response = ReceiveMessageResponse.builder()
                .messages(List.of(sqsMsg))
                .build();
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class))).thenReturn(response);
        when(sqsClient.deleteMessage(any(DeleteMessageRequest.class)))
                .thenReturn(DeleteMessageResponse.builder().build());

        target.poll();

        verify(deliverySelectionService).processSelectionRequest(any(DeliverySelectionMessage.class));
        verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
    }

    /**
     * UT-REQ-010-DS-POLL-002: メッセージが0件の場合、processSelectionRequest() が呼ばれないこと。
     */
    @Test
    @DisplayName("UT-REQ-010-DS-POLL-002: should_notProcess_when_noMessages")
    void testPoll_Success_NoMessages() {
        ReceiveMessageResponse response = ReceiveMessageResponse.builder()
                .messages(List.of())
                .build();
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class))).thenReturn(response);

        target.poll();

        verify(deliverySelectionService, never()).processSelectionRequest(any());
    }

    /**
     * UT-REQ-010-DS-POLL-003: SQS 受信時に例外が発生した場合、
     * エラーログが出力され処理が継続すること（例外が伝播しないこと）。
     */
    @Test
    @DisplayName("UT-REQ-010-DS-POLL-003: should_notThrow_when_sqsClientThrows")
    void testPoll_Failure_SqsClientThrows() {
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenThrow(new RuntimeException("SQS接続エラー"));

        // 例外が伝播しないこと
        target.poll();

        verify(deliverySelectionService, never()).processSelectionRequest(any());
    }

    /**
     * UT-REQ-010-DS-POLL-004: processSelectionRequest() が例外をスローした場合、
     * deleteMessage() が呼ばれないこと（可視性タイムアウト後に再試行させる設計）。
     */
    @Test
    @DisplayName("UT-REQ-010-DS-POLL-004: should_notDeleteMessage_when_processingFails")
    void testPoll_ProcessingFailure_ShouldNotDeleteMessage() throws Exception {
        DeliverySelectionMessage payload = new DeliverySelectionMessage(
                "order-002", "req-002",
                "東京都渋谷区1-1-1", 35.658, 139.701,
                "東京都新宿区2-2-2", 35.689, 139.692,
                List.of(new DeliverySelectionMessage.OrderItem("P-001", "ラーメン", 1)),
                "2026-07-31T10:00:00");

        String body = new ObjectMapper().writeValueAsString(payload);
        Message sqsMsg = Message.builder().body(body).receiptHandle("rh-002").build();

        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(List.of(sqsMsg)).build());
        doThrow(new RuntimeException("DB接続エラー"))
                .when(deliverySelectionService).processSelectionRequest(any());

        target.poll();

        // 処理失敗時は deleteMessage を呼ばない（可視性タイムアウト後に再試行）
        verify(sqsClient, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    @DisplayName("UT-REQ-010-DS-POLL-006: should_notifyAndDeleteMessage_when_noCandidate")
    void should_notifyAndDeleteMessage_when_noCandidate() throws Exception {
        DeliverySelectionMessage payload = new DeliverySelectionMessage(
                "order-003", "req-003",
                "東京都渋谷区1-1-1", 35.658, 139.701,
                "東京都新宿区2-2-2", 35.689, 139.692,
                List.of(), "2026-08-13T10:00:00");
        Message sqsMessage = Message.builder()
                .body(new ObjectMapper().writeValueAsString(payload))
                .receiptHandle("rh-003")
                .build();
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(sqsMessage).build());
        when(deliverySelectionService.processSelectionRequest(any()))
                .thenReturn(DeliverySelectionService.SelectionResult.NO_CANDIDATE);

        target.poll();

        verify(orderInfoInternalClient).notifyNoCandidate(payload);
        verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    @DisplayName("UT-REQ-010-DS-POLL-007: should_notDeleteMessage_when_internalHttpFails")
    void should_notDeleteMessage_when_internalHttpFails() throws Exception {
        DeliverySelectionMessage payload = new DeliverySelectionMessage(
                "order-004", "req-004",
                "東京都渋谷区1-1-1", 35.658, 139.701,
                "東京都新宿区2-2-2", 35.689, 139.692,
                List.of(), "2026-08-13T10:00:00");
        Message sqsMessage = Message.builder()
                .body(new ObjectMapper().writeValueAsString(payload))
                .receiptHandle("rh-004")
                .build();
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(sqsMessage).build());
        when(deliverySelectionService.processSelectionRequest(any()))
                .thenReturn(DeliverySelectionService.SelectionResult.NO_CANDIDATE);
        doThrow(new IllegalStateException("order-info unavailable"))
                .when(orderInfoInternalClient).notifyNoCandidate(any());

        target.poll();

        verify(sqsClient, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

        /**
         * UT-REQ-010-DS-POLL-005: 旧形式メッセージ（deliveryAddress や未知キーを含む）でも
         * デシリアライズでき、処理後に削除されること。
         */
        @Test
        @DisplayName("UT-REQ-010-DS-POLL-005: should_processLegacyMessage_when_legacyFieldsIncluded")
        void testPoll_LegacyMessage_ShouldProcessAndDelete() {
                String legacyBody = "{" +
                                "\"orderId\":\"order-legacy-001\"," +
                                "\"selectionRequestId\":\"req-legacy-001\"," +
                                "\"storeAddress\":\"東京都渋谷区1-1-1\"," +
                                "\"storeLat\":35.658," +
                                "\"storeLon\":139.701," +
                                "\"deliveryAddress\":\"東京都新宿区2-2-2\"," +
                                "\"customerLat\":35.689," +
                                "\"customerLon\":139.692," +
                                "\"items\":[{\"productId\":\"P-001\",\"productName\":\"ラーメン\",\"quantity\":1}]," +
                                "\"timestamp\":\"2026-07-31T10:00:00\"," +
                                "\"unknownField\":\"ignored\"" +
                                "}";
                Message sqsMsg = Message.builder().body(legacyBody).receiptHandle("rh-legacy-001").build();

                ReceiveMessageResponse response = ReceiveMessageResponse.builder()
                                .messages(List.of(sqsMsg))
                                .build();
                when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class))).thenReturn(response);
                when(sqsClient.deleteMessage(any(DeleteMessageRequest.class)))
                                .thenReturn(DeleteMessageResponse.builder().build());

                target.poll();

                verify(deliverySelectionService).processSelectionRequest(any(DeliverySelectionMessage.class));
                verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
        }
}
