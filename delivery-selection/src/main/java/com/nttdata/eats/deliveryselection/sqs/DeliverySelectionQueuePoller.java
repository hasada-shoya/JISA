package com.nttdata.eats.deliveryselection.sqs;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.deliveryselection.internal.OrderInfoInternalClient;
import com.nttdata.eats.deliveryselection.selection.service.DeliverySelectionService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.*;

import java.util.List;

/**
 * SQS FIFO (DeliverySelectionQueue) ポーリングコンポーネント。
 * IAM: sqs:ReceiveMessage, sqs:DeleteMessage, sqs:GetQueueAttributes
 * TODO: REQ-010 ポーリング間隔・可視性タイムアウトをLL設計で確定すること
 */
@Component
public class DeliverySelectionQueuePoller {

    private static final Logger log = LoggerFactory.getLogger(DeliverySelectionQueuePoller.class);

    private final SqsClient sqsClient;
    private final String queueUrl;
    private final ObjectMapper objectMapper;
    private final DeliverySelectionService deliverySelectionService;
    private final OrderInfoInternalClient orderInfoInternalClient;

    public DeliverySelectionQueuePoller(
            @Value("${AWS_REGION:ap-northeast-1}") String region,
            @Value("${DELIVERY_SELECTION_QUEUE_URL:http://localhost:4566/000000000000/eats-delivery-selection.fifo}") String queueUrl,
            DeliverySelectionService deliverySelectionService,
            OrderInfoInternalClient orderInfoInternalClient) {
        this.sqsClient = SqsClient.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
        this.queueUrl = queueUrl;
        this.objectMapper = new ObjectMapper();
        this.deliverySelectionService = deliverySelectionService;
        this.orderInfoInternalClient = orderInfoInternalClient;
    }

    /**
     * SQS ポーリング。fixedDelay はLL設計で調整すること。
     * TODO: REQ-010 VisibilityTimeout・エラー時の可視化戻し実装
     */
    @Scheduled(fixedDelayString = "${eats.sqs.poll-interval-ms:5000}")
    public void poll() {
        try {
            ReceiveMessageRequest request = ReceiveMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .maxNumberOfMessages(10)
                    .waitTimeSeconds(20) // Long Polling
                    .build();

            List<Message> messages = sqsClient.receiveMessage(request).messages();
            for (Message msg : messages) {
                processMessage(msg);
            }
        } catch (Exception ex) {
            log.error("SQS ポーリングエラー: {}", ex.getMessage(), ex);
        }
    }

    private void processMessage(Message msg) {
        try {
            DeliverySelectionMessage payload = objectMapper.readValue(
                    msg.body(), DeliverySelectionMessage.class);
            DeliverySelectionService.SelectionResult result =
                    deliverySelectionService.processSelectionRequest(payload);
            if (result == DeliverySelectionService.SelectionResult.NO_CANDIDATE) {
                orderInfoInternalClient.notifyNoCandidate(payload);
            }

            // 処理成功後にメッセージを削除
            sqsClient.deleteMessage(DeleteMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(msg.receiptHandle())
                    .build());
            log.info("SQSメッセージ処理完了: orderId={}", payload.orderId());
        } catch (Exception ex) {
            // TODO: REQ-010 Dead Letter Queue への移送またはリトライポリシーをLL設計で定義
            log.error("SQSメッセージ処理失敗: messageId={}, error={}", msg.messageId(), ex.getMessage(), ex);
        }
    }

    @PreDestroy
    public void close() {
        sqsClient.close();
    }
}
