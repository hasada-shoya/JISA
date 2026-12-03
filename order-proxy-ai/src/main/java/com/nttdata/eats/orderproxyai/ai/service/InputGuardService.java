package com.nttdata.eats.orderproxyai.ai.service;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 入力禁止情報チェックサービス。
 * TODO: REQ-009 禁止パターンをLL設計で確定する（生成AI方針より）
 */
@Service
public class InputGuardService {

    private static final List<Pattern> PROHIBITED_PATTERNS = List.of(
            Pattern.compile("(?:password|secret|token|api.?key)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(?:credit.?card|card.?number|\\b\\d{16}\\b)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(?:マイナンバー|\\b\\d{12}\\b)"),
            Pattern.compile("(?:account.?number|口座|contract.?number|customer.?id)", Pattern.CASE_INSENSITIVE)
    );

    /**
     * 入力が禁止情報を含むか判定する。
     * TODO: REQ-009 禁止パターンリストをLL設計で定義
     */
    public boolean isProhibited(String input) {
        if (input == null || input.isBlank()) {
            return false;
        }
        return PROHIBITED_PATTERNS.stream().anyMatch(pattern -> pattern.matcher(input).find());
    }
}
