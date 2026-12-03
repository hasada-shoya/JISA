package com.nttdata.eats.inquiryai.bedrock;

import java.util.List;
import software.amazon.awssdk.services.bedrockruntime.model.Message;
import software.amazon.awssdk.services.bedrockruntime.model.ToolUseBlock;

/**
 * Bedrock クライアントインターフェース。
 * IAM: bedrock:InvokeModel (AiBackendTaskRole)
 * VPCE: BedrockVpce (cfn-template.yaml lines 342-366)
 */
public interface BedrockClient {

    /**
     * Bedrock Converse APIへ会話履歴を送り、次の応答を返す。
     * @param messages Tool use結果を含む会話履歴
     * @return モデル応答
     */
    ConverseTurn converse(List<Message> messages);

    record ConverseTurn(
            String stopReason,
            Message assistantMessage,
            List<ToolUseBlock> toolUses,
            String text) {
    }
}
