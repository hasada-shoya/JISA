package com.nttdata.eats.deliveryselection.internal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

import com.nttdata.eats.deliveryselection.sqs.DeliverySelectionMessage;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

class OrderInfoInternalClientTest {

    private MockRestServiceServer server;
    private OrderInfoInternalClient target;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        target = new OrderInfoInternalClient(
            builder.baseUrl("http://order-info.internal").build());
    }

    @Test
        @DisplayName("UT-REQ-010-DS-HTTP-001: should_complete_when_orderInfoReturns204")
    void should_complete_when_orderInfoReturns204() {
        server.expect(requestTo(
                        "http://order-info.internal/internal/orders/order-001/delivery-selection/no-candidate"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"selectionRequestId":"selection-001","reasonCode":"NO_ELIGIBLE_COURIER"}
                        """))
                .andRespond(withNoContent());

        target.notifyNoCandidate(buildMessage());

        server.verify();
    }

    @Test
        @DisplayName("UT-REQ-010-DS-HTTP-002: should_propagateException_when_orderInfoReturnsNon2xx")
    void should_propagateException_when_orderInfoReturnsNon2xx() {
        server.expect(requestTo(
                        "http://order-info.internal/internal/orders/order-001/delivery-selection/no-candidate"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> target.notifyNoCandidate(buildMessage()))
                .isInstanceOf(HttpServerErrorException.class);
        server.verify();
    }

    private DeliverySelectionMessage buildMessage() {
        return new DeliverySelectionMessage(
                "order-001", "selection-001",
                "store", 35.658, 139.701,
                "customer", 35.689, 139.692,
                List.of(), "2026-08-13T10:00:00");
    }
}