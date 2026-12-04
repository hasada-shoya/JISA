package com.nttdata.eats.inquiryai.ai.service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** 利用者向け最終回答への内部Tool use表現の流出を検出する。 */
final class FinalAnswerGuard {

    private static final Pattern XML_TOOL_PATTERN =
            Pattern.compile("(?is)<\\s*(?:invoke|tool(?:\\s*[_-]?use)?|function(?:\\s*[_-]?call)?)(?:\\s|>|/)");

    private static final Pattern JSON_TOOL_PATTERN =
            Pattern.compile("(?i)(?:\\\"?(?:tool[_ -]?use|tool[_ -]?result|function[_ -]?call|recipient)\\\"?\\s*:)");

    private static final Pattern TOOL_NAME_PATTERN =
            Pattern.compile("(?i)(^|[^a-z0-9_])(get[_ -]?my[_ -]?recent[_ -]?orders"
                    + "|get[_ -]?order[_ -]?detail"
                    + "|escalate[_ -]?to[_ -]?human"
                    + "|tool[_ -]?arguments?"
                    + "|tool[_ -]?inputs?)($|[^a-z0-9_])");

    private static final List<String> INTERNAL_MARKERS = List.of(
            "tool use",
            "tool_use",
            "tool result",
            "tool_result",
            "recipient",
            "function_call",
            "function call");

    boolean containsInternalSyntax(String answer) {
        if (answer == null || answer.isBlank()) {
            return false;
        }

        String normalized = normalize(answer);

        if (XML_TOOL_PATTERN.matcher(normalized).find()
                || JSON_TOOL_PATTERN.matcher(normalized).find()
                || TOOL_NAME_PATTERN.matcher(normalized).find()) {
            return true;
        }

        return INTERNAL_MARKERS.stream()
                .anyMatch(marker -> containsAsText(normalized, marker));
    }

    private static String normalize(String answer) {
        return answer
                .toLowerCase(Locale.ROOT)
                .replace('－', '-')
                .replaceAll("[\\u3000\\s]+", " ")
                .replaceAll("[<｛〔［「『【（《]", "<")
                .trim();
    }

    private static boolean containsAsText(String normalized, String marker) {
        int index = normalized.indexOf(marker);
        while (index >= 0) {
            boolean startOk = index == 0
                    || !Character.isLetterOrDigit(normalized.charAt(index - 1));
            int end = index + marker.length();
            boolean endOk = end == normalized.length()
                    || !Character.isLetterOrDigit(normalized.charAt(end));

            if (startOk && endOk) {
                return true;
            }

            index = normalized.indexOf(marker, index + 1);
        }
        return false;
    }
}
