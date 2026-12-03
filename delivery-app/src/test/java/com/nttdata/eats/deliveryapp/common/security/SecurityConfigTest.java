package com.nttdata.eats.deliveryapp.common.security;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nttdata.eats.deliveryapp.delivery.controller.DeliveryAppController;
import com.nttdata.eats.deliveryapp.delivery.service.DeliveryService;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = DeliveryAppController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DeliveryService deliveryService;

    @Test
    void shouldReturn200WhenCourierAccessesDeliveryApi() throws Exception {
        when(deliveryService.listAssignments("courier-001")).thenReturn(List.of());

        mockMvc.perform(get("/api/delivery-app/assignments")
                        .header("Authorization", bearerToken("courier-001", "courier")))
                .andExpect(status().isOk());
    }

    @Test
    void shouldReturn2xxWhenUnauthenticatedOptionsIsRequested() throws Exception {
        mockMvc.perform(options("/api/delivery-app/assignments"))
                .andExpect(status().is2xxSuccessful());
    }

    private String bearerToken(String sub, String group) {
        String payload = "{\"sub\":\"" + sub + "\",\"cognito:groups\":[\"" + group + "\"]}";
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return "Bearer eyJhbGciOiJSUzI1NiJ9." + encodedPayload + ".signature";
    }
}