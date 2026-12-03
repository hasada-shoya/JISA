package com.nttdata.eats.orderinfo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.cloud.aws.sqs.enabled=false",
    "eats.sqs.queue-url=http://localhost:4566/queue/test.fifo",
    "eats.sagemaker.endpoint-name=test-endpoint",
    "DELIVERY_SELECTION_QUEUE_URL=http://localhost:4566/queue/test.fifo"
})
class OrderInfoApplicationTest {
    @Test
    void contextLoads() {}
}
