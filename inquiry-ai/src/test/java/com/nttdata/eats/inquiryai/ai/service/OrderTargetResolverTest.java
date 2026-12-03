package com.nttdata.eats.inquiryai.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.nttdata.eats.inquiryai.ai.dto.InquiryConversationContext;
import com.nttdata.eats.inquiryai.ai.dto.InquiryIntent;
import com.nttdata.eats.inquiryai.ai.dto.InquiryOrderCandidate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.document.Document;

class OrderTargetResolverTest {

    private static final String LATEST_ID = "aa5749ce-ee24-4896-b73f-232407278660";
    private static final String PREVIOUS_ID = "fa904294-fbe4-4296-a964-5d77e685a8dd";

    private final OrderTargetResolver resolver = new OrderTargetResolver();

    @Test
    void should_resolveLatestOrder_when_latestDetailIsRequested() {
        OrderTargetResolver.Resolution resolution = resolver.resolve(
                "一番最近の注文の商品名を教えてください", null, null, recentOrders());

        assertThat(resolution.orderId()).isEqualTo(LATEST_ID);
        assertThat(resolution.intent()).isEqualTo(InquiryIntent.ORDER_DETAIL);
    }

    @Test
    void should_resolveOrder_when_timeWithSecondsIsUnique() {
        OrderTargetResolver.Resolution resolution = resolver.resolve(
                "08:04:22 の注文内容", null, null, recentOrders());

        assertThat(resolution.orderId()).isEqualTo(PREVIOUS_ID);
    }

    @Test
    void should_notResolveOrder_when_minuteMatchesMultipleOrders() {
        Document orders = Document.fromMap(Map.of("orders", Document.fromList(List.of(
                order(LATEST_ID, "2026-08-12T08:05:09"),
                order(PREVIOUS_ID, "2026-08-12T08:05:22")))));

        OrderTargetResolver.Resolution resolution = resolver.resolve(
                "8/12 08:05 の注文内容", null, null, orders);

        assertThat(resolution.orderId()).isNull();
    }

    @Test
    void should_resolveSecondCandidate_fromPreviousContext() {
        InquiryConversationContext context = new InquiryConversationContext(
                null,
                List.of(
                        new InquiryOrderCandidate(LATEST_ID, "2026-08-12T08:05:09"),
                        new InquiryOrderCandidate(PREVIOUS_ID, "2026-08-12T08:04:22")),
                InquiryIntent.ORDER_DETAIL);

        OrderTargetResolver.Resolution resolution = resolver.resolve(
                "上の2件目", null, context, recentOrders());

        assertThat(resolution.orderId()).isEqualTo(PREVIOUS_ID);
        assertThat(resolution.intent()).isEqualTo(InquiryIntent.ORDER_DETAIL);
    }

    @Test
    void should_resolveReferencedOrder_fromPreviousContext() {
        InquiryConversationContext context = new InquiryConversationContext(
                LATEST_ID, List.of(), InquiryIntent.ORDER_DETAIL);

        OrderTargetResolver.Resolution resolution = resolver.resolve(
                "その注文の商品名", null, context, recentOrders());

        assertThat(resolution.orderId()).isEqualTo(LATEST_ID);
    }

    @Test
    void should_extractUuidOrderId_fromQuestion() {
        OrderTargetResolver.Resolution resolution = resolver.resolve(
                LATEST_ID + " の注文内容", null, null, recentOrders());

        assertThat(resolution.orderId()).isEqualTo(LATEST_ID);
    }

    private Document recentOrders() {
        return Document.fromMap(Map.of("orders", Document.fromList(List.of(
                order(LATEST_ID, "2026-08-12T08:05:09"),
                order(PREVIOUS_ID, "2026-08-12T08:04:22")))));
    }

    private Document order(String orderId, String orderedAt) {
        return Document.fromMap(Map.of(
                "orderId", Document.fromString(orderId),
                "orderedAt", Document.fromString(orderedAt)));
    }
}