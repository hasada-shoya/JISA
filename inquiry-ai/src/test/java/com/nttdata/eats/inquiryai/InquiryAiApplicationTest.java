package com.nttdata.eats.inquiryai;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
    "BEDROCK_MODEL_ID=test-model",
    "AWS_REGION=ap-northeast-1"
})
class InquiryAiApplicationTest {
    @Test
    void contextLoads() {
        // context load check
    }
}
