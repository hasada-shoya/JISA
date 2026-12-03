package com.nttdata.eats.orderproxyai.order;

import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyResponse;
import com.nttdata.eats.orderproxyai.ai.exception.AiOrderException;
import com.nttdata.eats.orderproxyai.order.OrderInfoClientException.Outcome;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * order-info 内部クライアント実装。
 * Internal ALB 経由で order-info の POST /api/orders を呼び出す。
 * ALB URL: eats.internal.alb (CFn InternalAlb, path /api/orders*)
 * クライアント実装は完了しているが、現時点では Spring Bean 未有効化のため実行経路は未接続。
 */
@Component
public class DefaultOrderInfoClient implements OrderInfoClient {

    private static final Logger log = LoggerFactory.getLogger(DefaultOrderInfoClient.class);
    private static final String DEFAULT_ERROR_MESSAGE_ID = "MSG-AIO-001";
    private static final String ORDER_CREATION_ERROR_MESSAGE = "注文確定に失敗しました。";

    private final String orderInfoBaseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String defaultPaymentMethod;

    public DefaultOrderInfoClient(
            @Value("${ORDER_INFO_BASE_URL:http://localhost:8080}") String orderInfoBaseUrl,
            @Value("${ORDER_INFO_DEFAULT_PAYMENT_METHOD:credit_card}") String defaultPaymentMethod) {
        this.orderInfoBaseUrl = orderInfoBaseUrl;
        this.defaultPaymentMethod = normalizePaymentMethod(defaultPaymentMethod);
        this.httpClient = HttpClient.newHttpClient();
        this.objectMapper = new ObjectMapper();
    }

    private String normalizePaymentMethod(String paymentMethod) {
        return switch (paymentMethod.toUpperCase()) {
            case "CARD", "CREDIT_CARD" -> "credit_card";
            case "CASH" -> "cash";
            case "POINTS" -> "points";
            default -> throw new IllegalArgumentException(
                    "ORDER_INFO_DEFAULT_PAYMENT_METHOD が不正です: " + paymentMethod);
        };
    }

    /**
     * {@inheritDoc}
     */
    @Override
        public String createOrder(
            OrderSubmission submission,
            String authorizationHeader,
            String idempotencyKey) {
        try {
            int predictedDeliveryMinutes;
            try {
                predictedDeliveryMinutes = estimateDeliveryMinutes(submission, authorizationHeader);
            } catch (OrderInfoClientException ex) {
                throw ex;
            } catch (Exception ex) {
                throw toOrderCreationFailure(
                        "order-info 配達時間予測呼び出しで例外が発生しました。",
                        null,
                        ex,
                        Outcome.NOT_CREATED);
            }
            CreateOrderRequest request = new CreateOrderRequest(
                submission.merchantId(),
                    defaultPaymentMethod,
                    null,
                    null,
                    null,
                    predictedDeliveryMinutes,
                    0.0,
                    "other",
                    false,
                        submission.items().stream()
                            .map(item -> new CreateOrderItemRequest(item.itemId(), item.quantity()))
                            .toList());

            HttpRequest httpRequest = buildPostRequest(
                    orderInfoBaseUrl + "/api/orders",
                    authorizationHeader,
                    objectMapper.writeValueAsString(request),
                    idempotencyKey);
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            log.info("event=order_info_create_order status={}", response.statusCode());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw toOrderCreationFailure(
                        "order-info の注文作成 API が失敗しました。status=" + response.statusCode(),
                        extractMessageId(response.body()),
                    null,
                    response.statusCode() < 500 ? Outcome.NOT_CREATED : Outcome.UNKNOWN);
            }

            CreateOrderResponse createOrderResponse = objectMapper.readValue(response.body(), CreateOrderResponse.class);
            if (createOrderResponse.orderId() == null || createOrderResponse.orderId().isBlank()) {
                throw toOrderCreationFailure(
                    "order-info の注文作成 API 応答に orderId がありません。",
                    null,
                    null,
                    Outcome.UNKNOWN);
            }
            return createOrderResponse.orderId();
        } catch (AiOrderException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
                throw toOrderCreationFailure(
                    "order-info 注文作成呼び出しが中断されました。", null, ex, Outcome.UNKNOWN);
        } catch (Exception ex) {
                throw toOrderCreationFailure(
                    "order-info 注文作成呼び出しで例外が発生しました。", null, ex, Outcome.UNKNOWN);
        }
    }

        private int estimateDeliveryMinutes(OrderSubmission submission, String authorizationHeader)
            throws Exception {
        EstimateDeliveryRequest request = new EstimateDeliveryRequest(
            submission.merchantId(),
            submission.items().stream()
                .map(item -> new EstimateDeliveryItemRequest(item.itemId(), item.quantity()))
                .toList());
        HttpRequest httpRequest = buildPostRequest(
                orderInfoBaseUrl + "/api/orders/delivery-estimate",
                authorizationHeader,
                objectMapper.writeValueAsString(request));
        HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        log.info("event=order_info_delivery_estimate status={}", response.statusCode());

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw toOrderCreationFailure(
                    "order-info の配達時間予測 API が失敗しました。status=" + response.statusCode(),
                    extractMessageId(response.body()),
                    null,
                    Outcome.NOT_CREATED);
        }

        EstimateDeliveryResponse estimateResponse = objectMapper.readValue(response.body(), EstimateDeliveryResponse.class);
        if (estimateResponse.estimatedDeliveryMinutes() <= 0) {
                throw toOrderCreationFailure(
                    "order-info の配達時間予測 API 応答が不正です。",
                    null,
                    null,
                    Outcome.NOT_CREATED);
        }
        return estimateResponse.estimatedDeliveryMinutes();
    }

    private HttpRequest buildPostRequest(String url, String authorizationHeader, String body) {
        return buildPostRequest(url, authorizationHeader, body, null);
        }

        private HttpRequest buildPostRequest(
            String url,
            String authorizationHeader,
            String body,
            String idempotencyKey) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (authorizationHeader != null && !authorizationHeader.isBlank()) {
            builder.header(HttpHeaders.AUTHORIZATION, authorizationHeader);
        }
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            builder.header("X-Idempotency-Key", idempotencyKey);
        }
        return builder.build();
    }

    private String extractMessageId(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }
        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            JsonNode messageIdNode = rootNode.get("messageId");
            if (messageIdNode != null && messageIdNode.isTextual()) {
                String messageId = messageIdNode.asText();
                if (!messageId.isBlank()) {
                    return messageId;
                }
            }
        } catch (Exception ex) {
            log.debug("event=order_info_error_message_parse_failed", ex);
        }
        return null;
    }

        private OrderInfoClientException toOrderCreationFailure(
            String message,
            String messageId,
            Throwable cause,
            Outcome outcome) {
        log.error("event=order_info_client_failure message={}", message, cause);
        String resolvedMessageId = (messageId == null || messageId.isBlank())
                ? DEFAULT_ERROR_MESSAGE_ID
                : messageId;
        return new OrderInfoClientException(
                resolvedMessageId,
                ORDER_CREATION_ERROR_MESSAGE,
            cause,
            outcome);
    }

    private record EstimateDeliveryRequest(
            String storeId,
            List<EstimateDeliveryItemRequest> items) {}

    private record EstimateDeliveryItemRequest(
            String productId,
            int quantity) {}

    private record EstimateDeliveryResponse(
            int estimatedDeliveryMinutes,
            boolean fallbackUsed,
            String messageId) {}

    private record CreateOrderRequest(
            String restaurantId,
            String paymentMethod,
            String deliveryAddress,
            Double deliveryLat,
            Double deliveryLon,
            int predictedDeliveryMinutes,
            double deliveryFee,
            String deviceType,
            boolean isAppChannel,
            List<CreateOrderItemRequest> items) {}

    private record CreateOrderItemRequest(
            String productId,
            int quantity) {}

    private record CreateOrderResponse(
            String orderId,
            String orderStatus) {}
}
