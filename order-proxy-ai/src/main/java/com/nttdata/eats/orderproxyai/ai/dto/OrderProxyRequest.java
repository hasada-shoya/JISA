package com.nttdata.eats.orderproxyai.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 注文代行AI リクエスト DTO。
 * TODO: REQ-009 自然文「〇〇が食べたい」形式の入力
 */
public record OrderProxyRequest(
        @NotBlank(message = "ご要望を入力してください。")
        @Size(max = 500, message = "ご要望は500文字以内で入力してください。")
        String userInput
) {}
