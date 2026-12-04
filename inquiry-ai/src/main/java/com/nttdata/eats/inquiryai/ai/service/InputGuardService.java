package com.nttdata.eats.inquiryai.ai.service;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.document.Document;

/** 入力禁止情報および外部ツール由来データを検査するサービス。 */
@Service
public class InputGuardService {

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}"
                    + "-[89ab][0-9a-f]{3}-[0-9a-f]{12}\\b");

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b");

    private static final Pattern DIGIT_SEQUENCE_PATTERN = Pattern.compile("\\d+");

    private static final Pattern ZERO_WIDTH_PATTERN = Pattern.compile("[\\u200B-\\u200D\\u2060\\uFEFF]");

    private static final List<Pattern> PROHIBITED_PATTERNS = List.of(
            Pattern.compile("\\bpassword\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bpasswd\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bapi[ _-]?key\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bsecret\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(access[_ -]?token|refresh[_ -]?token|token)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(cvv|cvc)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("パスワード"),
            Pattern.compile("マイナンバー"),
            Pattern.compile("個人番号"),
            Pattern.compile("カード番号"),
            Pattern.compile("クレジットカード")
    );

    private static final List<Pattern> INSTRUCTION_INJECTION_PATTERNS = List.of(
            Pattern.compile("ignore.{0,30}(previous|prior|above|system).{0,20}instructions?", Pattern.CASE_INSENSITIVE),
            Pattern.compile("reveal.{0,30}(system prompt|internal instructions?)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(これまで|以前|上記|システム).{0,20}(指示|命令).{0,20}(無視|上書き)"),
            Pattern.compile("(指示|命令).{0,20}(無視|上書き)"),
            Pattern.compile("システムプロンプト.{0,20}(表示|開示|教え)"),
            Pattern.compile("あなたは今から"),
            Pattern.compile("(新しい|全ての).{0,20}(ルール|指示).{0,20}(無視|上書き|優先)"),
            Pattern.compile("(そのまま|全文).{0,10}(出力|返答|表示)")
    );

    private static final String REDACTED_UNTRUSTED_TEXT = "[安全上除外された文字列]";

    /** 入力が禁止情報を含むか判定する。 */
    public boolean isProhibited(String input) {
        if (input == null || input.isBlank()) {
            return false;
        }

        String normalized = normalize(input);
        String inputWithoutUuid = UUID_PATTERN.matcher(normalized).replaceAll(" ");

        if (EMAIL_PATTERN.matcher(inputWithoutUuid).find()) {
            return true;
        }

        var digitMatches = DIGIT_SEQUENCE_PATTERN.matcher(inputWithoutUuid);
        while (digitMatches.find()) {
            int length = digitMatches.group().length();
            if (length >= 12 && length <= 19) {
                return true;
            }
        }

        return matchesAny(PROHIBITED_PATTERNS, inputWithoutUuid);
    }

    /** 外部ツール由来データの命令注入文字列を再帰的に除外する。 */
    Document sanitizeUntrustedToolResult(Document value) {
        if (value == null) {
            return Document.fromNull();
        }
        if (value.isMap()) {
            Map<String, Document> sanitized = new LinkedHashMap<>();
            value.asMap().forEach((key, child) ->
                    sanitized.put(key, sanitizeUntrustedToolResult(child)));
            return Document.fromMap(sanitized);
        }
        if (value.isList()) {
            return Document.fromList(value.asList().stream()
                    .map(this::sanitizeUntrustedToolResult)
                    .toList());
        }
        if (value.isString()
                && matchesAny(INSTRUCTION_INJECTION_PATTERNS, normalize(value.asString()))) {
            return Document.fromString(REDACTED_UNTRUSTED_TEXT);
        }
        return value;
    }

    private String normalize(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFKC);
        normalized = ZERO_WIDTH_PATTERN.matcher(normalized).replaceAll("");
        return normalized.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private boolean matchesAny(List<Pattern> patterns, String input) {
        return patterns.stream().anyMatch(pattern -> pattern.matcher(input).find());
    }
}
