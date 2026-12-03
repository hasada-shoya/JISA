package com.nttdata.eats.orderinfo.order.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class OrderRepositoryTest {

    @Autowired private OrderRepository orderRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS delivery_candidates (
                    selection_request_id VARCHAR(64) NOT NULL,
                    order_id VARCHAR(64) NOT NULL,
                    rank INTEGER NOT NULL,
                    PRIMARY KEY (selection_request_id, rank)
                )
                """);
        jdbcTemplate.update("DELETE FROM delivery_candidates");
        jdbcTemplate.update(
                "INSERT INTO delivery_candidates (selection_request_id, order_id, rank) VALUES (?, ?, ?)",
                "selection-001", "order-001", 1);
        jdbcTemplate.update(
                "INSERT INTO delivery_candidates (selection_request_id, order_id, rank) VALUES (?, ?, ?)",
                "selection-002", "order-002", 1);
    }

    @Test
    @DisplayName("UT-REQ-004-REP-001: should_deleteOnlyCandidatesForSpecifiedOrder")
    void should_deleteOnlyCandidatesForSpecifiedOrder() {
        int deletedRows = orderRepository.deleteDeliveryCandidatesByOrderId("order-001");

        assertThat(deletedRows).isEqualTo(1);
        assertThat(candidateCount("order-001")).isZero();
        assertThat(candidateCount("order-002")).isEqualTo(1);
    }

    private int candidateCount(String orderId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM delivery_candidates WHERE order_id = ?", Integer.class, orderId);
    }
}