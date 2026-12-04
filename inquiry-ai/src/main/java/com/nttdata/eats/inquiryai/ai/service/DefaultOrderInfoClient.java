package com.nttdata.eats.inquiryai.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.document.Document;

/** Internal ALB経由で本人スコープのorder-infoを照会する実装。 */
@Component
public class DefaultOrderInfoClient implements OrderInfoClient {

    private static final Logger log = LoggerFactory.getLogger(DefaultOrderInfoClient.class);
    private static final Duration ORDER_INFO_TIMEOUT = Duration.ofSeconds(2);
    private static final int MAX_RESPONSE_BYTES = 1_000_000;
    private static final ZoneId JST = ZoneId.of("Asia/Tokyo");
    private static final List<String> DATE_TIME_FIELDS = List.of(
        "orderedAt", "createdAt", "orderDateTime", "changedAt");

    private final String orderInfoBaseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final RecentOrderNormalizer recentOrderNormalizer;

    public DefaultOrderInfoClient(@Value("${ORDER_INFO_BASE_URL:http://localhost:8080}") String orderInfoBaseUrl) {
        this.orderInfoBaseUrl = stripTrailingSlash(orderInfoBaseUrl);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(ORDER_INFO_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.objectMapper = new ObjectMapper();
        this.recentOrderNormalizer = new RecentOrderNormalizer();
    }

    @Override
    public Document getRecentOrders(int limit, String authorizationHeader) {
        if (limit <= 0) {
            return Document.fromMap(Map.of("orders", Document.fromList(List.of())));
        }
        JsonNode orders = getJson("/api/orders", authorizationHeader);
        if (!orders.isArray()) {
            return error("注文一覧を取得できませんでした。");
        }
        List<Document> results = recentOrderNormalizer.normalizeAndLimit(orders, limit).stream()
                .map(this::normalizeDateTimesToJst)
                .map(this::toDocument)
                .toList();
        return Document.fromMap(Map.of("orders", Document.fromList(results)));
    }

    @Override
    public Document getOrderStatus(String orderId, String authorizationHeader) {
        if (orderId == null || orderId.isBlank()) {
            return error("対象の注文が見つかりませんでした。");
        }
        JsonNode orders = getJson("/api/orders", authorizationHeader);
        if (!orders.isArray()) {
            return error("注文詳細を取得できませんでした。");
        }
        for (JsonNode order : orders) {
            if (order.path("orderId").isTextual()
                    && orderId.equals(order.path("orderId").asText())) {
                return toDocument(normalizeDateTimesToJst(order));
            }
        }
        return error("対象の注文が見つかりませんでした。");
    }

    private JsonNode getJson(String path, String authorizationHeader) {
        try {
            URI uri = URI.create(orderInfoBaseUrl + path);
            if (!"http".equalsIgnoreCase(uri.getScheme())
                    && !"https".equalsIgnoreCase(uri.getScheme())) {
                log.warn("event=order_info_tool_invalid_url path={}", path);
                return objectMapper.createObjectNode();
            }

            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(ORDER_INFO_TIMEOUT)
                    .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                    .GET();
            if (authorizationHeader != null && !authorizationHeader.isBlank()) {
                requestBuilder.header(HttpHeaders.AUTHORIZATION, authorizationHeader);
            }

            HttpResponse<String> response = httpClient.send(
                    requestBuilder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("event=order_info_tool_failed path={} status={}", path, response.statusCode());
                return objectMapper.createObjectNode();
            }

            String body = response.body();
            if (body == null || body.isBlank()) {
                log.warn("event=order_info_tool_empty_body path={}", path);
                return objectMapper.createObjectNode();
            }
            if (body.length() > MAX_RESPONSE_BYTES) {
                log.warn("event=order_info_tool_response_too_large path={} bytes={}", path, body.length());
                return objectMapper.createObjectNode();
            }
            return objectMapper.readTree(body);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("event=order_info_tool_interrupted path={}", path);
            return objectMapper.createObjectNode();
        } catch (IllegalArgumentException exception) {
            log.warn("event=order_info_tool_invalid_uri path={}", path);
            return objectMapper.createObjectNode();
        } catch (Exception exception) {
            log.warn("event=order_info_tool_exception path={}", path, exception);
            return objectMapper.createObjectNode();
        }
    }

    private Document toDocument(JsonNode node) {
        if (node == null || node.isNull()) {
            return Document.fromNull();
        }
        if (node.isObject()) {
            Map<String, Document> values = new LinkedHashMap<>();
            node.fields().forEachRemaining(entry -> values.put(entry.getKey(), toDocument(entry.getValue())));
            return Document.fromMap(values);
        }
        if (node.isArray()) {
            List<Document> values = new ArrayList<>();
            node.elements().forEachRemaining(value -> values.add(toDocument(value)));
            return Document.fromList(values);
        }
        if (node.isBoolean()) {
            return Document.fromBoolean(node.booleanValue());
        }
        if (node.isNumber()) {
            return Document.fromNumber(node.decimalValue());
        }
        return Document.fromString(node.asText());
    }

    private JsonNode normalizeDateTimesToJst(JsonNode source) {
        if (source == null) {
            return null;
        }
        JsonNode normalized = source.deepCopy();
        normalizeDateTimeFields(normalized);
        return normalized;
    }

    private void normalizeDateTimeFields(JsonNode node) {
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                JsonNode value = entry.getValue();
                if (DATE_TIME_FIELDS.contains(entry.getKey()) && value.isTextual()) {
                    ((com.fasterxml.jackson.databind.node.ObjectNode) node)
                            .put(entry.getKey(), toJstDateTime(value.asText()));
                } else {
                    normalizeDateTimeFields(value);
                }
            });
        } else if (node.isArray()) {
            node.elements().forEachRemaining(this::normalizeDateTimeFields);
        }
    }

    private String toJstDateTime(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(JST).toOffsetDateTime().toString();
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(value).atOffset(ZoneOffset.UTC)
                        .atZoneSameInstant(JST).toOffsetDateTime().toString();
            } catch (DateTimeParseException | DateTimeException invalidDateTime) {
                return value;
            }
        }
    }

    private Document error(String message) {
        return Document.fromMap(Map.of(
                "status", Document.fromString("error"),
                "message", Document.fromString(message)));
    }

    private String stripTrailingSlash(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "http://localhost:8080";
        }
        String stripped = baseUrl.trim();
        while (stripped.endsWith("/")) {
            stripped = stripped.substring(0, stripped.length() - 1);
        }
        return stripped.isBlank() ? "http://localhost:8080" : stripped;
    }
}
