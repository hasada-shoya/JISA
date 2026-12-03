package com.nttdata.eats.deliveryselection.internal;

import com.nttdata.eats.deliveryselection.sqs.DeliverySelectionMessage;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** order-info の内部APIを呼び出すクライアント。 */
@Component
public class OrderInfoInternalClient {

    private final RestClient restClient;

    @Autowired
    public OrderInfoInternalClient(
            RestClient.Builder restClientBuilder,
            @Value("${ORDER_INFO_INTERNAL_BASE_URL:http://localhost:8080}") String baseUrl,
            @Value("${ORDER_INFO_CONNECT_TIMEOUT_MS:2000}") int connectTimeoutMillis,
            @Value("${ORDER_INFO_READ_TIMEOUT_MS:2000}") int readTimeoutMillis) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMillis));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMillis));
        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    OrderInfoInternalClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /** 候補なしを通知する。非2xxまたは通信失敗時は例外を呼び出し元へ伝播する。 */
    public void notifyNoCandidate(DeliverySelectionMessage message) {
        restClient.post()
                .uri("/internal/orders/{orderId}/delivery-selection/no-candidate", message.orderId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new NoCandidateRequest(message.selectionRequestId(), "NO_ELIGIBLE_COURIER"))
                .retrieve()
                .toBodilessEntity();
    }

    record NoCandidateRequest(String selectionRequestId, String reasonCode) {
    }
}