package com.nttdata.eats.orderinfo.order.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrderItemIdTest {

    @Test
    void should_beEqual_when_orderIdAndLineNoMatch() {
        OrderItemId first = new OrderItemId("order-001", 1);
        OrderItemId second = new OrderItemId("order-001", 1);

        assertThat(first).isEqualTo(second);
        assertThat(first.hashCode()).isEqualTo(second.hashCode());
    }

    @Test
    void should_notBeEqual_when_lineNoDiffers() {
        OrderItemId first = new OrderItemId("order-001", 1);
        OrderItemId second = new OrderItemId("order-001", 2);

        assertThat(first).isNotEqualTo(second);
    }
}