package com.nttdata.eats.inquiryai.ai.service;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.document.Document;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DelayReasonResolverTest {

    private final DelayReasonResolver resolver = new DelayReasonResolver();

    @Test
    void shouldAddReason_whenStoreStatusNeedsAttention() {
        Document result = Document.fromMap(Map.of("status", Document.fromString("STORE_ACCEPTED")));

        Document resolved = resolver.addDelayReason(result);

        assertThat(resolved.asMap().get("delayReason").asString()).contains("店舗");
    }

    @Test
    void shouldAddReason_whenCourierSelectionIsInProgress() {
        Document result = Document.fromMap(Map.of("status", Document.fromString("DELIVERY_SELECTION_IN_PROGRESS")));

        Document resolved = resolver.addDelayReason(result);

        assertThat(resolved.asMap().get("delayReason").asString()).contains("配達員");
    }

    @Test
    void shouldNotGuessReason_whenStatusIsOutForDelivery() {
        Document result = Document.fromMap(Map.of("status", Document.fromString("OUT_FOR_DELIVERY")));

        Document resolved = resolver.addDelayReason(result);

        assertThat(resolved.asMap()).doesNotContainKey("delayReason");
    }
}
