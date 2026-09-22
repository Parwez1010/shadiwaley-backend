package com.shadiwaley.server.customer;

import com.shadiwaley.server.common.exception.GlobalExceptionHandler;
import com.shadiwaley.server.customer.api.controller.CustomerProfileController;
import com.shadiwaley.server.customer.application.service.CustomerProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CustomerProfileValidationTest {
    private CustomerProfileService service;
    private MockMvc mvc;
    private LocalValidatorFactoryBean validator;

    @BeforeEach
    void setup() {
        service = mock(CustomerProfileService.class);
        validator = new LocalValidatorFactoryBean();
        validator.setConfigurationInitializer(config -> config.clockProvider(() ->
                Clock.fixed(Instant.parse("2026-09-15T06:00:00Z"), ZoneOffset.UTC)));
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new CustomerProfileController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).setValidator(validator).build();
    }

    @AfterEach
    void closeValidator() {
        validator.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-02-08", "2027-01-01", "2008-09-16", "1965-09-15"})
    void rejectsInvalidBirthDatesBeforeCallingService(String dob) throws Exception {
        mvc.perform(patch("/api/v1/customer/profile").contentType("application/json")
                        .content("{\"profile\":{\"dateOfBirth\":\"" + dob + "\",\"candidateAge\":25}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].field").value("profile.dateOfBirth"))
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].message").value("Date of birth must give an age between 18 and 60 years"));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 17, 61, 32767})
    void rejectsInvalidExplicitAges(int age) throws Exception {
        mvc.perform(patch("/api/v1/customer/profile").contentType("application/json")
                        .content("{\"profile\":{\"candidateAge\":" + age + "}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("profile.candidateAge"));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "{\"profile\":{\"candidateFirstName\":\"Example\"}}",
            "{\"profile\":{\"candidateAge\":18}}", "{\"profile\":{\"candidateAge\":60}}",
            "{\"profile\":{\"dateOfBirth\":\"2008-09-15\"}}",
            "{\"profile\":{\"dateOfBirth\":\"1966-09-15\"}}",
            "{\"profile\":{\"dateOfBirth\":\"1965-09-16\"}}",
            "{\"profile\":{\"dateOfBirth\":\"2000-02-29\",\"candidateAge\":0}}"
    })
    void acceptsValidBoundariesPartialUpdatesAndBirthDatePrecedence(String body) throws Exception {
        mvc.perform(patch("/api/v1/customer/profile").contentType("application/json").content(body))
                .andExpect(status().isOk());
        verify(service).updateProfile(any());
    }
}
