package com.nttdata.eats.orderproxyai.mandate;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nttdata.eats.orderproxyai.common.api.ApiExceptionHandler;
import com.nttdata.eats.orderproxyai.common.security.SecurityConfig;
import com.nttdata.eats.orderproxyai.mandate.AiOrderDtos.ExecuteResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AiOrderMandateController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ApiExceptionHandler.class, SecurityConfig.class})
class AiOrderMandateControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private AiOrderMandateService mandateService;

    @Test
    void should_forwardUnapprovedRequestForAuditedRejection() throws Exception {
        when(mandateService.execute("USER-1", "Bearer token", "CAND-1", false))
                .thenReturn(new ExecuteResponse(
                        "REJECTED", null, null, null, "NOT_APPROVED"));

        mockMvc.perform(post("/api/ai/order/execute")
                .principal(new UsernamePasswordAuthenticationToken(
                    "USER-1", null, java.util.List.of()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":\"CAND-1\",\"approved\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectReason").value("NOT_APPROVED"));

        verify(mandateService).execute("USER-1", "Bearer token", "CAND-1", false);
    }
}