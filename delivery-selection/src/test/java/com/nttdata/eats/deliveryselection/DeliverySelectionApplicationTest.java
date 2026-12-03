package com.nttdata.eats.deliveryselection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/**
 * UT-REQ-010-DS-APP-001: アプリケーションコンテキスト起動テスト。
 */
@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;MODE=PostgreSQL",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.sql.init.mode=never",
    "spring.security.user.name=test",
    "spring.security.user.password=test",
    "DELIVERY_SELECTION_QUEUE_URL=http://localhost:4566/000000000000/test-delivery-selection.fifo",
    "eats.sqs.poll-interval-ms=99999999"
})
class DeliverySelectionApplicationTest {

    /** UT-REQ-010-DS-APP-001: コンテキストが正常に起動すること。 */
    @Test
    @DisplayName("UT-REQ-010-DS-APP-001: should_loadApplicationContext")
    void contextLoads() {
        // コンテキスト起動のみ検証
    }
}
