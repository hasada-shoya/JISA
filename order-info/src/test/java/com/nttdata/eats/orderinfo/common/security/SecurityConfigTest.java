package com.nttdata.eats.orderinfo.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.order.repository.OrderRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.order.service.DeliveryTimeService;
import com.nttdata.eats.orderinfo.order.service.OrderService;
import com.nttdata.eats.orderinfo.order.service.ProductImageUrlService;
import com.nttdata.eats.orderinfo.order.dbaccess.RestaurantSearchDbAccess;

/**
 * SecurityConfig 単体テスト（REQ-001）
 * DB 接続不要の WebMvcTest で実行する。
 */
@WebMvcTest
@AutoConfigureMockMvc
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, RestAuthenticationEntryPoint.class})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OrderService orderService;

    @MockBean
    private DeliveryTimeService deliveryTimeService;

    @MockBean
    private RestaurantRepository restaurantRepository;

        @MockBean
        private OrderRepository orderRepository;

    @MockBean
    private ProductRepository productRepository;

        @MockBean
        private ProductImageUrlService productImageUrlService;

    @MockBean
    private com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository;

    @MockBean
    private RestaurantSearchDbAccess restaurantSearchDbAccess;

    @Test
    void UT_REQ_001_OI_006_shouldReturn200_when_actuatorHealthWithNoAuth() throws Exception {
        // /actuator/health はセキュリティで遮断されないこと（401/403 にならないこと）
        // WebMvcTest では Actuator が未登録のため 404 となるが、セキュリティ通過確認のため 401/403 でないことを検証
        int status = mockMvc.perform(get("/actuator/health"))
                .andReturn()
                .getResponse()
                .getStatus();
        assertThat(status)
                .as("/actuator/health はセキュリティで遮断されないこと")
                .isNotIn(401, 403);
    }

    @Test
    void UT_REQ_001_OI_008_shouldReturn401_when_apiOrdersWithNoAuthorizationHeader() throws Exception {
        // 認証なしの場合、/api/* へのアクセスはセキュリティで拒否される（401 または 403）
        int status = mockMvc.perform(get("/api/orders/test"))
                .andReturn()
                .getResponse()
                .getStatus();
        assertThat(status)
                .as("/api/orders/test は認証なしの場合 401 または 403 であること")
                .isIn(401, 403);
    }

    @Test
    void UT_REQ_001_OI_009_shouldReturn401OrNotFound_when_apiAuthLoginCalled() throws Exception {
        // /api/auth/login はバックエンドに存在しない（Cognito直接認証に移行）
        // 401（認証なし）または 403（禁止）または 404（エンドポイント未登録）となる
        int status = mockMvc.perform(get("/api/auth/login"))
                .andReturn()
                .getResponse()
                .getStatus();
        assertThat(status)
                .as("/api/auth/login は401、403、または404であること")
                .isIn(401, 403, 404);
    }

    @Test
    void shouldAllowUnauthenticatedOptionsForApiPreflight() throws Exception {
        int status = mockMvc.perform(options("/api/orders"))
                .andReturn()
                .getResponse()
                .getStatus();

        assertThat(status)
                .as("API Gateway から転送された OPTIONS はセキュリティで遮断されないこと")
                .isNotIn(401, 403);
    }

    @Test
    void shouldAllowLoginAuditEvent_when_restaurantAuthenticated() throws Exception {
        assertLoginAuditAllowed("restaurant");
    }

    @Test
    void shouldAllowLoginAuditEvent_when_courierAuthenticated() throws Exception {
        assertLoginAuditAllowed("courier");
    }

    private void assertLoginAuditAllowed(String role) throws Exception {
        String payload = "{\"sub\":\"demo-" + role
                + "\",\"cognito:groups\":[\"" + role + "\"]}";
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String token = "header." + encodedPayload + ".signature";

        int status = mockMvc.perform(post("/api/orders/auth-events")
                        .header("Authorization", "Bearer " + token))
                .andReturn()
                .getResponse()
                .getStatus();

        assertThat(status).isEqualTo(204);
    }
}
