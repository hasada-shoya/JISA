package com.nttdata.eats.orderinfo.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JwtAuthenticationFilter 単体テスト（REQ-001）
 */
class JwtAuthenticationFilterTest {

    private JwtAuthenticationFilter filter;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter();
        objectMapper = new ObjectMapper();
        SecurityContextHolder.clearContext();
    }

    /** JWT ペイロードを base64url エンコードして "header.payload.sig" 形式のトークンを生成 */
    private String buildJwt(Map<String, Object> payload) throws Exception {
        String json = objectMapper.writeValueAsString(payload);
        String encoded = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(json.getBytes(StandardCharsets.UTF_8));
        return "eyJhbGciOiJSUzI1NiJ9." + encoded + ".dummy-signature";
    }

    @Test
    void UT_REQ_001_OI_001_shouldSetConsumerRole_when_groupsContainConsumer() throws Exception {
        String jwt = buildJwt(Map.of(
                "sub", "user-001",
                "cognito:groups", new String[]{"consumer"}
        ));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + jwt);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo("user-001");
        assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_CONSUMER");
    }

    @Test
    void UT_REQ_001_OI_002_shouldSetRestaurantRole_when_groupsContainRestaurant() throws Exception {
        String jwt = buildJwt(Map.of(
                "sub", "staff-001",
                "cognito:groups", new String[]{"restaurant"}
        ));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + jwt);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_RESTAURANT");
    }

    @Test
    void UT_REQ_001_OI_003_shouldDefaultToConsumer_when_groupsMissing() throws Exception {
        String jwt = buildJwt(Map.of("sub", "user-002"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + jwt);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_CONSUMER");
    }

    @Test
    void UT_REQ_001_OI_004_shouldRemainUnauthenticated_when_noAuthorizationHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void UT_REQ_001_OI_005_shouldRemainUnauthenticated_when_invalidJwtFormat() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer not.a.valid.jwt.here.extra");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        // 不正 JWT でも例外なく次フィルターへ通過（未認証のまま）
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void UT_REQ_010_OI_001_shouldUseSub_when_restaurantIsAuthenticated() throws Exception {
        String jwt = buildJwt(Map.of(
                "sub", "cognito-uuid-staff-001",
                "cognito:groups", new String[]{"restaurant"}
        ));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + jwt);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo("cognito-uuid-staff-001");
        assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_RESTAURANT");
    }
}
