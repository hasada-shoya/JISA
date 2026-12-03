package com.nttdata.eats.orderproxyai.bedrock;

/**
 * Bedrock クライアントインターフェース。
 * IAM: bedrock:InvokeModel (AiBackendTaskRole)
 * VPCE: BedrockVpce (cfn-template.yaml lines 342-366)
 */
public interface BedrockClient {
    /**
     * Bedrock モデルにプロンプトを送信して応答テキストを返す。
     * TODO: REQ-009 タイムアウト制御をLL設計で定義
     */
    String invoke(String prompt);
}
