package com.nttdata.eats.deliveryapp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:testdb;MODE=PostgreSQL",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.sql.init.schema-locations=classpath:schema.sql",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class DeliveryAppApplicationTest {
    @Test
    void contextLoads() {
        // TODO: REQ-006, REQ-007 コンテキストロードテスト
    }
}
