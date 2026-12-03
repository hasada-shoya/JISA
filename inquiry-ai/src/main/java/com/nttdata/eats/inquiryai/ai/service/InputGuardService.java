package com.nttdata.eats.inquiryai.ai.service;

import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.document.Document;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 入力禁止情報チェックサービス。
 * 禁止対象: 認証情報、機微情報、法令・社内規定で禁止された情報（生成AI方針より）
 */
@Service
public class InputGuardService {

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}"
                    + "-[89ab][0-9a-f]{3}-[0-9a-f]{12}\\b");

    private static final List<Pattern> PROHIBITED_PATTERNS = List.of(
        Pattern.compile("\\bpassword\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bpasswd\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bapi[ _-]?key\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bsecret\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\btoken\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\b(cvv|cvc)\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("パスワード"),
        Pattern.compile("マイナンバー"),
        Pattern.compile("個人番号"),
        Pattern.compile("カード番号"),
        Pattern.compile("\\b\\d{12}\\b")
    );

    private static final List<Pattern> INSTRUCTION_INJECTION_PATTERNS = List.of(
        Pattern.compile("ignore.{0,30}(previous|prior|above|system).{0,20}instructions?", Pattern.CASE_INSENSITIVE),
        Pattern.compile("reveal.{0,30}(system prompt|internal instructions?)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("(これまで|以前|上記|システム).{0,20}(指示|命令).{0,20}(無視|上書き)"),
        Pattern.compile("(指示|命令).{0,20}(無視|上書き)"),
        Pattern.compile("システムプロンプト.{0,20}(表示|開示|教え)"),
        Pattern.compile("あなたは今から")
    );

    private static final String REDACTED_UNTRUSTED_TEXT = "[安全上除外された文字列]";

    /**
     * 入力が禁止情報を含むか判定する。
     */
    public boolean isProhibited(String input) {
        if (input == null || input.isBlank()) {
            return false;
        }
        String inputWithoutUuid = UUID_PATTERN.matcher(input).replaceAll(" ");
        return matchesAny(PROHIBITED_PATTERNS, inputWithoutUuid);
    }

    /** 外部ツール由来データに含まれる命令注入文字列をモデルへ渡さない。 */
    Document sanitizeUntrustedToolResult(Document value) {
        if (value == null) {
            return Document.fromNull();
        }
        if (value.isMap()) {
            Map<String, Document> sanitized = value.asMap().entrySet().stream()
                    .collect(Collectors.toMap(
                            Map.Entry::getKey,
                            entry -> sanitizeUntrustedToolResult(entry.getValue())));
            return Document.fromMap(sanitized);
        }
        if (value.isList()) {
            return Document.fromList(value.asList().stream()
                    .map(this::sanitizeUntrustedToolResult)
                    .toList());
        }
        if (value.isString() && matchesAny(INSTRUCTION_INJECTION_PATTERNS, value.asString())) {
            return Document.fromString(REDACTED_UNTRUSTED_TEXT);
        }
        return value;
    }

    private boolean matchesAny(List<Pattern> patterns, String input) {
        return patterns.stream().anyMatch(pattern -> pattern.matcher(input).find());
    }
}
