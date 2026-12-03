package com.nttdata.eats.inquiryai.ai.service;

import com.nttdata.eats.inquiryai.ai.dto.InquiryConversationContext;
import com.nttdata.eats.inquiryai.ai.dto.InquiryIntent;
import com.nttdata.eats.inquiryai.ai.dto.InquiryOrderCandidate;
import com.nttdata.eats.inquiryai.ai.dto.InquiryRequest;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import software.amazon.awssdk.core.document.Document;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 質問文と前ターン状態から対象注文を決定的に解決する。 */
final class OrderTargetResolver {


    private static final Logger log =
            LoggerFactory.getLogger(OrderTargetResolver.class);



        private static final Pattern ORDER_ID = Pattern.compile(
            "(?:ORD-\\d{8}-\\d{3}|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}"
                + "-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12})");
    // private static final Pattern CANDIDATE_NUMBER = Pattern.compile( "(?:上の)?(10|[1-9])件目");
    private static final Pattern CANDIDATE_NUMBER =
        Pattern.compile(
            "(?:上の)?(10|[1-9])件目"
            + "|^(10|[1-9])$"
            + "|^(１０|[１-９])$"
            + "|最初"
            + "|一番上"
            + "|上のやつ"
            + "|上の注文"
        );
    private static final Pattern DATE_TIME = Pattern.compile(
            "(?:(\\d{4})[年/])?(\\d{1,2})[月/](\\d{1,2})日?\\s*"
                    + "(\\d{1,2})(?:時|:)(\\d{2})(?:(?:分|:)(\\d{2})秒?)?");
        private static final Pattern TIME_ONLY = Pattern.compile(
            "(?<!\\d)(\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?!\\d)");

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
        Optional<String> dateTime = resolveDateTime(question, candidates);
        if (dateTime.isPresent()) {
            return new Resolution(dateTime.get(), candidates, intent, "ordered_at");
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
        
        
        String normalized =
                question.replace("注文ID", "")
                        .replace("注文", "")
                        .replace(":", "")
                        .replace("：", "")
                        .trim();

        Matcher matcher = ORDER_ID.matcher(normalized);

        if (matcher.find()) {
            return Optional.of(matcher.group());
        }
        
        
        if (explicitOrderId != null && !explicitOrderId.isBlank()) {
            return Optional.of(explicitOrderId);
        }
        // Matcher matcher = ORDER_ID.matcher(question);
        matcher = ORDER_ID.matcher(question);
        if (!matcher.find()) {
            return Optional.empty();
        }
        String orderId = matcher.group();
        return matcher.find() ? Optional.empty() : Optional.of(orderId);
    }

    // private Optional<String> resolveCandidateNumber(
    //         String question, InquiryConversationContext context) {
    //     if (context == null || context.candidates() == null) {
    //         return Optional.empty();
    //     }
    //     Matcher matcher = CANDIDATE_NUMBER.matcher(question);
    //     if (!matcher.find()) {
    //         return Optional.empty();
    //     }
    //     int index = Integer.parseInt(matcher.group(1)) - 1;
    //     if (matcher.find() || index >= context.candidates().size()) {
    //         return Optional.empty();
    //     }
    //     return Optional.of(context.candidates().get(index).orderId());
    // }

    private Optional<String> resolveCandidateNumber(
            String question,
            InquiryConversationContext context) {


        log.info("resolveCandidateNumber question={}", question);

        if (context == null) {
            log.info("context is null");
        } else {
            log.info("candidate size={}",
                    context.candidates() == null
                            ? null
                            : context.candidates().size());
        }


        if (context == null || context.candidates() == null) {
            return Optional.empty();
        }

        String normalized = question
                .trim()
                .replace('１', '1')
                .replace('２', '2')
                .replace('３', '3')
                .replace('４', '4')
                .replace('５', '5')
                .replace('６', '6')
                .replace('７', '7')
                .replace('８', '8')
                .replace('９', '9')
                .replace('０', '0');

        // 「最初」「一番上」対応
        if (normalized.contains("最初")
                || normalized.contains("一番上")
                || normalized.contains("上のやつ")
                || normalized.contains("上の注文")) {

            return Optional.of(
                    context.candidates().get(0).orderId());
        }

        // 「1」「2」「3」対応
        if (normalized.matches("^\\d+$")) {

            int index = Integer.parseInt(normalized) - 1;

            if (index >= 0
                    && index < context.candidates().size()) {

                return Optional.of(
                        context.candidates()
                                .get(index)
                                .orderId());
            }
        }

        Matcher matcher = Pattern.compile("(10|[1-9])件目")
                .matcher(normalized);

        if (!matcher.find()) {
            return Optional.empty();
        }

        int index = Integer.parseInt(matcher.group(1)) - 1;

        if (index < 0
                || index >= context.candidates().size()) {

            return Optional.empty();
        }

        log.info("selected order id={}",
                context.candidates()
                        .get(index)
                        .orderId());

        return Optional.of(
                context.candidates()
                        .get(index)
                        .orderId());
    }

    private Optional<String> resolveDateTime(
            String question, List<InquiryOrderCandidate> candidates) {
        Matcher matcher = DATE_TIME.matcher(question);
        if (!matcher.find()) {
            return resolveTimeOnly(question, candidates);
        }
        Integer year = matcher.group(1) == null ? null : Integer.valueOf(matcher.group(1));
        int month = Integer.parseInt(matcher.group(2));
        int day = Integer.parseInt(matcher.group(3));
        int hour = Integer.parseInt(matcher.group(4));
        int minute = Integer.parseInt(matcher.group(5));
        Integer second = matcher.group(6) == null ? null : Integer.valueOf(matcher.group(6));
        List<String> matches = candidates.stream()
                .filter(candidate -> matchesDateTime(
                        candidate.orderedAt(), year, month, day, hour, minute, second))
                .map(InquiryOrderCandidate::orderId)
                .toList();
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    private Optional<String> resolveTimeOnly(
            String question, List<InquiryOrderCandidate> candidates) {
        Matcher matcher = TIME_ONLY.matcher(question);
        if (!matcher.find()) {
            return Optional.empty();
        }
        int hour = Integer.parseInt(matcher.group(1));
        int minute = Integer.parseInt(matcher.group(2));
        Integer second = matcher.group(3) == null ? null : Integer.valueOf(matcher.group(3));
        List<String> matches = candidates.stream()
                .filter(candidate -> matchesTime(candidate.orderedAt(), hour, minute, second))
                .map(InquiryOrderCandidate::orderId)
                .toList();
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    private boolean matchesTime(String value, int hour, int minute, Integer second) {
        return matchesDateTime(value, null, month(value), day(value), hour, minute, second);
    }

    private int month(String value) {
        return parseLocalDateTime(value).map(LocalDateTime::getMonthValue).orElse(-1);
    }

    private int day(String value) {
        return parseLocalDateTime(value).map(LocalDateTime::getDayOfMonth).orElse(-1);
    }

    private boolean matchesDateTime(
            String value,
            Integer year,
            int month,
            int day,
            int hour,
            int minute,
            Integer second) {
        try {
            LocalDateTime orderedAt = parseLocalDateTime(value).orElseThrow();
            return (year == null || orderedAt.getYear() == year)
                    && orderedAt.getMonthValue() == month
                    && orderedAt.getDayOfMonth() == day
                    && orderedAt.getHour() == hour
                    && orderedAt.getMinute() == minute
                    && (second == null || orderedAt.getSecond() == second);
        } catch (DateTimeParseException | java.util.NoSuchElementException invalidDateTime) {
            return false;
        }
    }

    private Optional<LocalDateTime> parseLocalDateTime(String value) {
        try {
            return Optional.of(OffsetDateTime.parse(value).toLocalDateTime());
        } catch (DateTimeParseException ignored) {
            try {
                return Optional.of(LocalDateTime.parse(value));
            } catch (DateTimeParseException invalidDateTime) {
                return Optional.empty();
            }
        }
    }

    private List<InquiryOrderCandidate> candidates(Document recentOrders) {
        if (recentOrders == null || !recentOrders.isMap()) {
            return List.of();
        }
        Document orders = recentOrders.asMap().get("orders");
        if (orders == null || !orders.isList()) {
            return List.of();
        }
        List<InquiryOrderCandidate> candidates = new ArrayList<>();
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
            OffsetDateTime.parse(value);
            return true;
        } catch (DateTimeParseException ignored) {
            try {
                LocalDateTime.parse(value);
                return true;
            } catch (DateTimeParseException invalidDateTime) {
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

    // private boolean hasReferenceWord(String question) {
    //     return question.contains("それ")|| question.contains("その注文");
    // }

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