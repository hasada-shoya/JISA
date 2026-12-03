package com.nttdata.eats.inquiryai.ai.service;

import java.util.List;
import java.util.Locale;

/** 利用者向け最終回答への内部Tool use表現の流出を検出する。 */
final class FinalAnswerGuard {

    private static final List<String> INTERNAL_MARKERS = List.of(
            "<invoke",
            "</invoke>",
            "get_my_recent_orders",
            "get_order_detail",
            "escalate_to_human",
            "tool_use",
            "tool_result",
            "tool arguments",
            "tool input");

    boolean containsInternalSyntax(String answer) {
        if (answer == null) {
            return false;
        }
        String normalized = answer.toLowerCase(Locale.ROOT);
        return INTERNAL_MARKERS.stream().anyMatch(normalized::contains);
    }
}