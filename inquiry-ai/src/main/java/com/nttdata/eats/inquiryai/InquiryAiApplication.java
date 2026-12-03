package com.nttdata.eats.inquiryai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * inquiry-ai ECS サービス エントリーポイント。
 * CFn: InquiryAiTaskDefinition, port 8082
 * 主な責務: POST /api/inquiry-ai/ask → Bedrock invoke (REQ-008)
 * 使用VPCE: BedrockVpce (bedrock:InvokeModel)
 */
@SpringBootApplication
public class InquiryAiApplication {
    public static void main(String[] args) {
        SpringApplication.run(InquiryAiApplication.class, args);
    }
}
