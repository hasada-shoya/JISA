package com.nttdata.eats.inquiryai.ai.service;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import software.amazon.awssdk.core.document.Document;

import com.nttdata.eats.inquiryai.ai.dto.InquiryConversationContext;
import com.nttdata.eats.inquiryai.ai.dto.InquiryIntent;
import com.nttdata.eats.inquiryai.ai.dto.InquiryOrderCandidate;

/** 質問文と前ターン状態から対象注文を決定的に解決する。 */
final class OrderTargetResolver {

    private static final Pattern ORDER_ID = Pattern.compile(
            "(?:ORD-\\d{8}-\\d{3}|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}"
                    + "-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12})");
    private static final Pattern CANDIDATE_NUMBER = Pattern.compile("(?:上の)?(10|[1-9])件目");

    Resolution resolve(
            String question,
            String explicitOrderId,
            InquiryConversationContext context,
            Document recentOrders) {
        List<InquiryOrderCandidate> candidates = candidates(recentOrders);
        InquiryIntent intent = resolveIntent(question, context);

        Optional<String> explicit = resolveExplicitOrderId(question, explicitOrderId);
        if (explicit.isPresent()) {
            return new Resolution(explicit.get(), candidates, intent, "order_id");
        }

        Optional<String> numbered = resolveCandidateNumber(question, context);
        if (numbered.isPresent()) {
            return new Resolution(numbered.get(), candidates, intent, "candidate_number");
        }

        if (hasReferenceWord(question) && context != null && context.resolvedOrderId() != null) {
            return new Resolution(context.resolvedOrderId(), candidates, intent, "reference_word");
        }

        if ((isLatestQuestion(question) || isRecentDetailQuestion(question)) && !candidates.isEmpty()) {
            return new Resolution(candidates.getFirst().orderId(), candidates, intent, "latest");
        }

        if (candidates.size() == 1) {
            return new Resolution(candidates.getFirst().orderId(), candidates, intent, "single_order");
        }
        return new Resolution(null, candidates, intent, "unresolved");
    }

    private Optional<String> resolveExplicitOrderId(String question, String explicitOrderId) {
        Matcher matcher = ORDER_ID.matcher(question);
        if (matcher.find()) {
            return Optional.of(matcher.group());
        }
        if (explicitOrderId != null && !explicitOrderId.isBlank()) {
            return Optional.of(explicitOrderId);
        }
        return Optional.empty();
    }

    private Optional<String> resolveCandidateNumber(
            String question,
            InquiryConversationContext context) {
        if (context == null || context.candidates() == null || context.candidates().isEmpty()) {
            return Optional.empty();
        }

        String normalized = question.trim()
                .replace('１', '1').replace('２', '2').replace('３', '3')
                .replace('４', '4').replace('５', '5').replace('６', '6')
                .replace('７', '7').replace('８', '8').replace('９', '9')
                .replace('０', '0');

        if (normalized.contains("最初") || normalized.contains("一番上")
                || normalized.contains("上のやつ") || normalized.contains("上の注文")) {
            return Optional.of(context.candidates().getFirst().orderId());
        }

        if (normalized.matches("^\\d+$")) {
            int index = Integer.parseInt(normalized) - 1;
            if (index >= 0 && index < context.candidates().size()) {
                return Optional.of(context.candidates().get(index).orderId());
            }
            return Optional.empty();
        }

        Matcher matcher = CANDIDATE_NUMBER.matcher(normalized);
        if (!matcher.find()) {
            return Optional.empty();
        }
        int index = Integer.parseInt(matcher.group(1)) - 1;
        if (index < 0 || index >= context.candidates().size()) {
            return Optional.empty();
        }
        return Optional.of(context.candidates().get(index).orderId());
    }

    private List<InquiryOrderCandidate> candidates(Document recentOrders) {
        if (recentOrders == null || !recentOrders.isMap()) {
            return List.of();
        }
        Document orders = recentOrders.asMap().get("orders");
        if (orders == null || !orders.isList()) {
            return List.of();
        }
        List<InquiryOrderCandidate> candidates = new java.util.ArrayList<>();
        for (Document order : orders.asList()) {
            if (!order.isMap()) {
                continue;
            }
            Document orderId = order.asMap().get("orderId");
            Document orderedAt = order.asMap().get("orderedAt");
            if (orderId != null && orderId.isString()
                    && orderedAt != null && orderedAt.isString()
                    && isValidDateTime(orderedAt.asString())) {
                candidates.add(new InquiryOrderCandidate(orderId.asString(), orderedAt.asString()));
            }
        }
        return List.copyOf(candidates);
    }

    private boolean isValidDateTime(String value) {
        try {
            java.time.OffsetDateTime.parse(value);
            return true;
        } catch (java.time.format.DateTimeParseException ignored) {
            try {
                java.time.LocalDateTime.parse(value);
                return true;
            } catch (java.time.format.DateTimeParseException invalidDateTime) {
                return false;
            }
        }
    }

    private InquiryIntent resolveIntent(String question, InquiryConversationContext context) {
        if (question.matches(".*(商品名|注文内容|何を注文|数量|何個).*")) {
            return InquiryIntent.ORDER_DETAIL;
        }
        if (question.matches(".*(配達|届|注文状況|状態).*")) {
            return InquiryIntent.DELIVERY_STATUS;
        }
        if (question.matches(".*(店舗|営業).*")) {
            return InquiryIntent.STORE_STATUS;
        }
        if (isLatestQuestion(question) || question.contains("最近")) {
            return InquiryIntent.RECENT_ORDER;
        }
        if ((hasReferenceWord(question) || CANDIDATE_NUMBER.matcher(question).find())
                && context != null && context.lastIntent() != null) {
            return context.lastIntent();
        }
        return InquiryIntent.OTHER;
    }

    private boolean isLatestQuestion(String question) {
        return question.contains("最新")
                || question.contains("一番最近")
                || question.contains("直近");
    }

    private boolean isRecentDetailQuestion(String question) {
        return question.contains("最近")
                || question.contains("何を注文")
                || question.contains("注文しましたっけ");
    }

    private boolean hasReferenceWord(String question) {
        return question.contains("それ")
                || question.contains("その注文")
                || question.contains("この注文")
                || question.contains("この件")
                || question.contains("さっきの注文")
                || question.contains("対象の注文")
                || question.contains("該当注文")
                || question.contains("そのやつ")
                || question.contains("同じ注文");
    }

    record Resolution(
            String orderId,
            List<InquiryOrderCandidate> candidates,
            InquiryIntent intent,
            String method) {

        InquiryConversationContext toContext() {
            return new InquiryConversationContext(orderId, candidates, intent);
        }
    }
}
