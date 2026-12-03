package com.nttdata.eats.inquiryai.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.stream.StreamSupport;

/** 本人注文一覧を問い合わせAI向けの確定順へ正規化する。 */
final class RecentOrderNormalizer {

    List<JsonNode> normalizeAndLimit(JsonNode orders, int limit) {
        if (orders == null || !orders.isArray()) {
            return List.of();
        }
        return StreamSupport.stream(orders.spliterator(), false)
                .sorted(orderComparator())
                .limit(limit)
                .toList();
    }

    private Comparator<JsonNode> orderComparator() {
        return Comparator
                .comparing((JsonNode order) -> parseOrderedAt(order).isEmpty())
                .thenComparing(
                        order -> parseOrderedAt(order).orElse(Instant.MIN),
                        Comparator.reverseOrder())
                .thenComparing(order -> order.path("orderId").asText(""));
    }

    private java.util.Optional<Instant> parseOrderedAt(JsonNode order) {
        String orderedAt = order.path("orderedAt").asText("");
        if (orderedAt.isBlank()) {
            return java.util.Optional.empty();
        }
        try {
            return java.util.Optional.of(OffsetDateTime.parse(orderedAt).toInstant());
        } catch (DateTimeParseException ignored) {
            try {
                return java.util.Optional.of(LocalDateTime.parse(orderedAt).toInstant(ZoneOffset.UTC));
            } catch (DateTimeParseException invalidDateTime) {
                return java.util.Optional.empty();
            }
        }
    }
}