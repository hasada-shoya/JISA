package com.nttdata.eats.orderinfo.sqs;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

/**
 * SQS FIFO キュー (DeliverySelectionQueue) への送信クライアント。
 * IAM: sqs:SendMessage
 * TODO: REQ-003 注文作成完了後に呼び出す
 */
@Component
public class DeliverySelectionQueueSender {

    private final SqsClient sqsClient;
    private final String queueUrl;
    private final ObjectMapper objectMapper;
        private final DeliverySelectionOutboxRepository outboxRepository;

    public DeliverySelectionQueueSender(
            @Value("${AWS_REGION:ap-northeast-1}") String region,
            @Value("${DELIVERY_SELECTION_QUEUE_URL:http://localhost:4566/000000000000/eats-delivery-selection.fifo}") String queueUrl,
            DeliverySelectionOutboxRepository outboxRepository) {
        this.sqsClient = SqsClient.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
        this.queueUrl = queueUrl;
        this.objectMapper = new ObjectMapper();
        this.outboxRepository = outboxRepository;
    }

    /** DB更新と同一トランザクションで配達員選定要求をOutboxへ登録する。 */
    public void send(DeliverySelectionMessage message) {
        try {
            LocalDateTime now = LocalDateTime.now();
            DeliverySelectionOutboxEntity event = new DeliverySelectionOutboxEntity();
            event.setEventId(UUID.randomUUID().toString());
            event.setOrderId(message.orderId());
            event.setSelectionRequestId(message.selectionRequestId());
            event.setPayload(objectMapper.writeValueAsString(message));
            event.setStatus("PENDING");
            event.setAttemptCount(0);
            event.setAvailableAt(now);
            event.setCreatedAt(now);
            outboxRepository.save(event);
        } catch (Exception ex) {
            throw new RuntimeException("配達員選定Outbox登録失敗: " + ex.getMessage(), ex);
        }
    }

    /** Outbox PublisherからFIFOキューへ保存済みペイロードを送信する。 */
    void publish(DeliverySelectionOutboxEntity event) {
        sqsClient.sendMessage(SendMessageRequest.builder()
                .queueUrl(queueUrl)
                .messageBody(event.getPayload())
                .messageGroupId(event.getOrderId())
                .messageDeduplicationId(event.getSelectionRequestId())
                .build());
    }

    @PreDestroy
    public void close() {
        sqsClient.close();
    }
}
