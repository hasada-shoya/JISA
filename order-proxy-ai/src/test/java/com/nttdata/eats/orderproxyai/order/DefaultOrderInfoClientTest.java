package com.nttdata.eats.orderproxyai.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyResponse;
import com.nttdata.eats.orderproxyai.ai.exception.AiOrderException;
import com.nttdata.eats.orderproxyai.order.OrderInfoClientException.Outcome;
import com.nttdata.eats.orderproxyai.order.OrderInfoClient.OrderItem;
import com.nttdata.eats.orderproxyai.order.OrderInfoClient.OrderSubmission;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DefaultOrderInfoClientTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void should_createOrder_when_orderInfoApisReturnSuccess() throws Exception {
        List<CapturedRequest> capturedRequests = new ArrayList<>();
        startServer(capturedRequests, 200, "{\"estimatedDeliveryMinutes\":32,\"fallbackUsed\":false,\"messageId\":null}", 201,
                "{\"orderId\":\"ORD-20260731-0001\",\"orderStatus\":\"CREATED\"}");

        DefaultOrderInfoClient client = new DefaultOrderInfoClient(baseUrl(), "CREDIT_CARD");
        OrderProxyResponse.OrderCandidate candidate = new OrderProxyResponse.OrderCandidate(
                "CAND-1",
                "PROD-100",
                "豚骨ラーメン",
                2,
                850,
                1700,
                "REST-100",
                "博多とんこつ",
                "東京都渋谷区1-1-1",
                1850);

        String orderId = client.createOrder(candidate, "Bearer test-token", "ai-order-EXEC-1");

        assertEquals("ORD-20260731-0001", orderId);
        assertEquals(2, capturedRequests.size());

        CapturedRequest estimateRequest = capturedRequests.get(0);
        assertEquals("/api/orders/delivery-estimate", estimateRequest.path());
        assertEquals("Bearer test-token", estimateRequest.authorization());

        JsonNode estimateBody = OBJECT_MAPPER.readTree(estimateRequest.body());
        assertEquals("REST-100", estimateBody.path("storeId").asText());
        assertEquals("PROD-100", estimateBody.path("items").get(0).path("productId").asText());
        assertEquals(2, estimateBody.path("items").get(0).path("quantity").asInt());

        CapturedRequest createOrderRequest = capturedRequests.get(1);
        assertEquals("/api/orders", createOrderRequest.path());
        assertEquals("Bearer test-token", createOrderRequest.authorization());
        assertEquals("ai-order-EXEC-1", createOrderRequest.idempotencyKey());

        JsonNode createBody = OBJECT_MAPPER.readTree(createOrderRequest.body());
        assertEquals("REST-100", createBody.path("restaurantId").asText());
        assertEquals("credit_card", createBody.path("paymentMethod").asText());
        assertEquals(32, createBody.path("predictedDeliveryMinutes").asInt());
        assertEquals(0.0, createBody.path("deliveryFee").asDouble());
        assertEquals("other", createBody.path("deviceType").asText());
        assertEquals(false, createBody.path("isAppChannel").asBoolean());
        assertEquals("PROD-100", createBody.path("items").get(0).path("productId").asText());
        assertEquals(2, createBody.path("items").get(0).path("quantity").asInt());
    }

        @Test
        void should_sendAllItems_whenSubmissionContainsMultipleItems() throws Exception {
                List<CapturedRequest> capturedRequests = new ArrayList<>();
                startServer(capturedRequests, 200,
                                "{\"estimatedDeliveryMinutes\":32,\"fallbackUsed\":false,\"messageId\":null}",
                                201,
                                "{\"orderId\":\"ORD-2\",\"orderStatus\":\"CREATED\"}");
                DefaultOrderInfoClient client = new DefaultOrderInfoClient(baseUrl(), "POINTS");
                OrderSubmission submission = new OrderSubmission(
                                "REST-100",
                                List.of(new OrderItem("PROD-100", 1), new OrderItem("PROD-200", 2)));

                client.createOrder(submission, "Bearer test-token", "ai-order-EXEC-2");

                JsonNode estimateBody = OBJECT_MAPPER.readTree(capturedRequests.get(0).body());
                JsonNode createBody = OBJECT_MAPPER.readTree(capturedRequests.get(1).body());
                assertEquals(2, estimateBody.path("items").size());
                assertEquals("PROD-200", estimateBody.path("items").get(1).path("productId").asText());
                assertEquals(2, createBody.path("items").size());
                assertEquals(2, createBody.path("items").get(1).path("quantity").asInt());
        }

    @Test
    void should_throwOrderCreationFailure_when_orderCreateApiReturnsError() throws Exception {
        List<CapturedRequest> capturedRequests = new ArrayList<>();
        startServer(capturedRequests, 200, "{\"estimatedDeliveryMinutes\":25,\"fallbackUsed\":false,\"messageId\":null}", 500,
                "{\"messageId\":\"MSG-ORDER-001\"}");

        DefaultOrderInfoClient client = new DefaultOrderInfoClient(baseUrl(), "CARD");
        OrderProxyResponse.OrderCandidate candidate = new OrderProxyResponse.OrderCandidate(
                "CAND-1",
                "PROD-100",
                "豚骨ラーメン",
                1,
                850,
                850,
                "REST-100",
                "博多とんこつ",
                "東京都渋谷区1-1-1",
                900);

        AiOrderException exception = assertThrows(
                AiOrderException.class,
                () -> client.createOrder(candidate, "Bearer test-token"));

        assertEquals(AiOrderException.ErrorType.ORDER_CREATION_FAILURE, exception.getErrorType());
        assertEquals("MSG-ORDER-001", exception.getMessageId());
        assertEquals(Outcome.UNKNOWN, ((OrderInfoClientException) exception).getOutcome());
        assertNotNull(exception.getMessage());
        assertEquals(2, capturedRequests.size());
    }

    @Test
    void should_throwOrderCreationFailure_when_deliveryEstimateApiReturnsError() throws Exception {
        List<CapturedRequest> capturedRequests = new ArrayList<>();
        startServer(capturedRequests, 503, "{\"messageId\":\"MSG-ORDER-001\"}", 201,
                "{\"orderId\":\"ORD-UNUSED\",\"orderStatus\":\"CREATED\"}");

        DefaultOrderInfoClient client = new DefaultOrderInfoClient(baseUrl(), "CARD");
        OrderProxyResponse.OrderCandidate candidate = new OrderProxyResponse.OrderCandidate(
                "CAND-1",
                "PROD-100",
                "豚骨ラーメン",
                1,
                850,
                850,
                "REST-100",
                "博多とんこつ",
                "東京都渋谷区1-1-1",
                900);

        AiOrderException exception = assertThrows(
                AiOrderException.class,
                () -> client.createOrder(candidate, "Bearer test-token"));

        assertEquals(AiOrderException.ErrorType.ORDER_CREATION_FAILURE, exception.getErrorType());
        assertEquals("MSG-ORDER-001", exception.getMessageId());
        assertEquals(Outcome.NOT_CREATED, ((OrderInfoClientException) exception).getOutcome());
        assertEquals(1, capturedRequests.size());
        assertEquals("/api/orders/delivery-estimate", capturedRequests.getFirst().path());
    }

    @Test
    void should_fallbackMessageId_when_orderCreateApiErrorBodyHasNoMessageId() throws Exception {
        List<CapturedRequest> capturedRequests = new ArrayList<>();
        startServer(capturedRequests, 200, "{\"estimatedDeliveryMinutes\":25,\"fallbackUsed\":false,\"messageId\":null}", 500,
                "{\"error\":\"internal error\"}");

        DefaultOrderInfoClient client = new DefaultOrderInfoClient(baseUrl(), "CARD");
        OrderProxyResponse.OrderCandidate candidate = new OrderProxyResponse.OrderCandidate(
                "CAND-1",
                "PROD-100",
                "豚骨ラーメン",
                1,
                850,
                850,
                "REST-100",
                "博多とんこつ",
                "東京都渋谷区1-1-1",
                900);

        AiOrderException exception = assertThrows(
                AiOrderException.class,
                () -> client.createOrder(candidate, "Bearer test-token"));

        assertEquals(AiOrderException.ErrorType.ORDER_CREATION_FAILURE, exception.getErrorType());
        assertEquals("MSG-AIO-001", exception.getMessageId());
        assertEquals(2, capturedRequests.size());
    }

    @Test
    void should_throwOrderCreationFailure_when_estimatedDeliveryMinutesIsZero() throws Exception {
        List<CapturedRequest> capturedRequests = new ArrayList<>();
        startServer(capturedRequests, 200, "{\"estimatedDeliveryMinutes\":0,\"fallbackUsed\":false,\"messageId\":null}", 201,
                "{\"orderId\":\"ORD-UNUSED\",\"orderStatus\":\"CREATED\"}");

        DefaultOrderInfoClient client = new DefaultOrderInfoClient(baseUrl(), "CARD");
        OrderProxyResponse.OrderCandidate candidate = new OrderProxyResponse.OrderCandidate(
                "CAND-1",
                "PROD-100",
                "豚骨ラーメン",
                1,
                850,
                850,
                "REST-100",
                "博多とんこつ",
                "東京都渋谷区1-1-1",
                900);

        AiOrderException exception = assertThrows(
                AiOrderException.class,
                () -> client.createOrder(candidate, "Bearer test-token"));

        assertEquals(AiOrderException.ErrorType.ORDER_CREATION_FAILURE, exception.getErrorType());
        assertEquals("MSG-AIO-001", exception.getMessageId());
        assertEquals(1, capturedRequests.size());
        assertEquals("/api/orders/delivery-estimate", capturedRequests.getFirst().path());
    }

    @Test
    void should_throwOrderCreationFailure_when_orderCreateApiReturnsBlankOrderId() throws Exception {
        List<CapturedRequest> capturedRequests = new ArrayList<>();
        startServer(capturedRequests, 200, "{\"estimatedDeliveryMinutes\":25,\"fallbackUsed\":false,\"messageId\":null}", 201,
                "{\"orderId\":\"\",\"orderStatus\":\"CREATED\"}");

        DefaultOrderInfoClient client = new DefaultOrderInfoClient(baseUrl(), "CARD");
        OrderProxyResponse.OrderCandidate candidate = new OrderProxyResponse.OrderCandidate(
                "CAND-1",
                "PROD-100",
                "豚骨ラーメン",
                1,
                850,
                850,
                "REST-100",
                "博多とんこつ",
                "東京都渋谷区1-1-1",
                900);

        AiOrderException exception = assertThrows(
                AiOrderException.class,
                () -> client.createOrder(candidate, "Bearer test-token"));

        assertEquals(AiOrderException.ErrorType.ORDER_CREATION_FAILURE, exception.getErrorType());
        assertEquals("MSG-AIO-001", exception.getMessageId());
        assertEquals(2, capturedRequests.size());
    }

    @Test
    void should_throwOrderCreationFailure_when_orderCreateApiResponseMissesOrderId() throws Exception {
        List<CapturedRequest> capturedRequests = new ArrayList<>();
        startServer(capturedRequests, 200, "{\"estimatedDeliveryMinutes\":25,\"fallbackUsed\":false,\"messageId\":null}", 201,
                "{\"orderStatus\":\"CREATED\"}");

        DefaultOrderInfoClient client = new DefaultOrderInfoClient(baseUrl(), "CARD");
        OrderProxyResponse.OrderCandidate candidate = new OrderProxyResponse.OrderCandidate(
                "CAND-1",
                "PROD-100",
                "豚骨ラーメン",
                1,
                850,
                850,
                "REST-100",
                "博多とんこつ",
                "東京都渋谷区1-1-1",
                900);

        AiOrderException exception = assertThrows(
                AiOrderException.class,
                () -> client.createOrder(candidate, "Bearer test-token"));

        assertEquals(AiOrderException.ErrorType.ORDER_CREATION_FAILURE, exception.getErrorType());
        assertEquals("MSG-AIO-001", exception.getMessageId());
        assertEquals(2, capturedRequests.size());
    }

    private void startServer(
            List<CapturedRequest> capturedRequests,
            int estimateStatus,
            String estimateBody,
            int createStatus,
            String createBody) throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/orders/delivery-estimate", exchange -> {
            capturedRequests.add(capture(exchange));
            writeResponse(exchange, estimateStatus, estimateBody);
        });
        server.createContext("/api/orders", exchange -> {
            capturedRequests.add(capture(exchange));
            writeResponse(exchange, createStatus, createBody);
        });
        server.start();
    }

    private String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    private CapturedRequest capture(com.sun.net.httpserver.HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        String idempotencyKey = exchange.getRequestHeaders().getFirst("X-Idempotency-Key");
        return new CapturedRequest(exchange.getRequestURI().getPath(), authorization, idempotencyKey, body);
    }

    private void writeResponse(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] responseBytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, responseBytes.length);
        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(responseBytes);
        }
    }

        private record CapturedRequest(
                        String path,
                        String authorization,
                        String idempotencyKey,
                        String body) {}
}
