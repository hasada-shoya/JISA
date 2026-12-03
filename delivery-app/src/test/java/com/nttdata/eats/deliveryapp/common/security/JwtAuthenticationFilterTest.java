package com.nttdata.eats.deliveryapp.common.security;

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

class JwtAuthenticationFilterTest {

    private JwtAuthenticationFilter filter;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter();
        objectMapper = new ObjectMapper();
        SecurityContextHolder.clearContext();
    }

    private String buildJwt(Map<String, Object> payload) throws Exception {
        String json = objectMapper.writeValueAsString(payload);
        String encoded = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(json.getBytes(StandardCharsets.UTF_8));
        return "eyJhbGciOiJSUzI1NiJ9." + encoded + ".dummy-signature";
    }

    @Test
    void shouldUseSub_when_courierRoleIsAuthenticated() throws Exception {
        String jwt = buildJwt(Map.of(
                "sub", "cognito-sub-001",
                "cognito:groups", new String[]{"courier"}
        ));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + jwt);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo("cognito-sub-001");
        assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_COURIER");
    }

    @Test
    void shouldUseSub_when_courierRoleHasOnlyStandardClaims() throws Exception {
        String jwt = buildJwt(Map.of(
                "sub", "cognito-sub-003",
                "cognito:groups", new String[]{"courier"}
        ));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + jwt);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo("cognito-sub-003");
        assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_COURIER");
    }

    @Test
    void shouldRemainUnauthenticated_when_subIsBlank() throws Exception {
        String jwt = buildJwt(Map.of(
                "sub", "   ",
                "cognito:groups", new String[]{"courier"}
        ));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + jwt);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
