package com.shadiwaley.server.revenue.application.service;

import com.shadiwaley.server.common.exception.GlobalExceptionHandler;
import com.shadiwaley.server.revenue.api.controller.PlanPricingController;
import com.shadiwaley.server.revenue.dto.response.PlanVersionResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest
@ContextConfiguration(classes = {PlanPricingController.class, GlobalExceptionHandler.class, PlanPricingControllerTest.Security.class})
class PlanPricingControllerTest {
    @TestConfiguration @EnableMethodSecurity
    static class Security {
        @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
            return http.csrf(csrf -> csrf.disable()).authorizeHttpRequests(a -> a.anyRequest().authenticated()).build();
        }
    }
    @Autowired MockMvc mvc;
    @MockBean PlanPricingService pricing;
    private static final String PATH = "/api/v1/admin/revenue/plans/SIX_MONTH_999/versions";
    private static final String BODY = """
            {"expectedCurrentVersionId":"11111111-1111-1111-1111-111111111111",
             "amount":1199.00,"currency":"INR","changeReason":"New price"}
            """;

    @Test @WithMockUser(roles = "ADMIN")
    void adminPublishesUsingExistingApiEnvelopeAndStableCode() throws Exception {
        UUID version = UUID.randomUUID();
        when(pricing.publish(eq("SIX_MONTH_999"), any())).thenReturn(new PlanVersionResponse(version, "SIX_MONTH_999", 2,
                new BigDecimal("1199.00"), "INR", 180, "ONE_TIME", Instant.now(), UUID.randomUUID(), "New price"));
        mvc.perform(post(PATH).contentType("application/json").content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.data.id").value(version.toString()))
                .andExpect(jsonPath("$.data.planCode").value("SIX_MONTH_999"));
    }

    @Test @WithMockUser(roles = "CRM_AGENT")
    void crmCannotPublishOrReadPriceHistory() throws Exception {
        mvc.perform(post(PATH).contentType("application/json").content(BODY)).andExpect(status().isForbidden());
        mvc.perform(get(PATH)).andExpect(status().isForbidden());
        verifyNoInteractions(pricing);
    }

    @Test @WithMockUser(roles = "SUPER_ADMIN")
    void rejectsFractionalPaiseAndReturnsConflictForStaleVersion() throws Exception {
        mvc.perform(post(PATH).contentType("application/json").content(BODY.replace("1199.00", "1199.001")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(pricing);
        when(pricing.publish(anyString(), any())).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Price changed"));
        mvc.perform(post(PATH).contentType("application/json").content(BODY)).andExpect(status().isConflict());
    }
}
