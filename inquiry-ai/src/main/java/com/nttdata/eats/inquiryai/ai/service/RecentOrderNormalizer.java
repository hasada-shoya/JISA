package com.nttdata.eats.inquiryai.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;

/** 本人注文一覧を問い合わせAI向けの確定順へ正規化する。 */
final class RecentOrderNormalizer {

    List<JsonNode> normalizeAndLimit(JsonNode orders, int limit) {
        if (orders == null || !orders.isArray() || limit <= 0) {
            return List.of();
        }

        return StreamSupport.stream(orders.spliterator(), false)
                .map(order -> new DatedOrder(order, parseOrderedAt(order)))
                .sorted(orderComparator())
                .limit(limit)
                .map(DatedOrder::order)
                .toList();
    }

    private Comparator<DatedOrder> orderComparator() {
        return Comparator
                .comparing(DatedOrder::orderedAtIsMissing)
                .thenComparing(
                        datedOrder -> datedOrder.orderedAt().orElse(Instant.MIN),
                        Comparator.reverseOrder())
                .thenComparing(datedOrder -> datedOrder.order().path("orderId").asText(""));
    }

    private Optional<Instant> parseOrderedAt(JsonNode order) {
        String orderedAt = order.path("orderedAt").asText("");
        if (orderedAt.isBlank()) {
            return Optional.empty();
        }

        try {
            return Optional.of(OffsetDateTime.parse(orderedAt).toInstant());
        } catch (DateTimeParseException ignored) {
            try {
                return Optional.of(LocalDateTime.parse(orderedAt).toInstant(ZoneOffset.UTC));
            } catch (DateTimeParseException invalidDateTime) {
                return Optional.empty();
            }
        }
    }

    private record DatedOrder(JsonNode order, Optional<Instant> orderedAt) {
        boolean orderedAtIsMissing() {
            return orderedAt.isEmpty();
        }
    }
}
