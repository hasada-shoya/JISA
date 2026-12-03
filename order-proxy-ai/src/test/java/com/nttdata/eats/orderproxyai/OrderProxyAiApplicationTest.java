package com.nttdata.eats.orderproxyai;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
    "BEDROCK_MODEL_ID=test-model",
    "SERVER_PORT=8083",
    "AWS_REGION=ap-northeast-1"
})
class OrderProxyAiApplicationTest {
    @Test
    void contextLoads() {
        // TODO: REQ-009 コンテキストロードテスト
    }
}
